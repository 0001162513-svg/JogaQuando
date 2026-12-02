package com.agendagamer.api.controller;

import java.util.Map;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import com.agendagamer.api.config.SessionStore;
import com.agendagamer.api.dto.GameDtos.ModerationRequest;
import com.agendagamer.api.exception.ApiException;
import com.agendagamer.api.service.ModerationService;
import com.agendagamer.api.service.GameService;
import com.agendagamer.api.dto.GameDtos;

@RestController
@RequestMapping("/api/administrador")
public class AdminController {
  private final ModerationService moderation;
  private final GameService games;
  private final SessionStore sessions;
  public AdminController(ModerationService moderation,GameService games,SessionStore sessions){this.moderation=moderation;this.games=games;this.sessions=sessions;}

  @PutMapping("/jogos/{id}")
  public Map<String,String> editGame(@RequestHeader("Authorization") String h,@PathVariable int id,@RequestBody GameDtos.GameRequest request){
    games.updateGameAsAdmin(admin(h),id,request);
    return Map.of("mensagem","Jogo atualizado pelo administrador");
  }

  @PostMapping(value="/jogos/{id}/imagem", consumes=MediaType.MULTIPART_FORM_DATA_VALUE)
  public Map<String,String> editGameImage(@RequestHeader("Authorization") String h,@PathVariable int id,@RequestPart("arquivo") MultipartFile file){
    games.updateGameImageAsAdmin(admin(h),id,file);
    return Map.of("mensagem","Imagem do jogo atualizada");
  }

  @GetMapping("/moderacao/{tipo}")
  public Object list(@RequestHeader("Authorization") String h,@PathVariable String tipo){return moderation.list(admin(h),tipo);}

  @GetMapping("/historico-banimentos")
  public Object history(@RequestHeader("Authorization") String h){return moderation.history(admin(h));}

  @PatchMapping("/moderacao/{tipo}/{id}")
  public Map<String,String> update(@RequestHeader("Authorization") String h,@PathVariable String tipo,@PathVariable int id,@RequestBody ModerationRequest request){
    SessionStore.User administrator=admin(h);
    moderation.update(administrator,tipo,id,request);
    if("desativo".equals(request.estado())) {
      if("players".equals(tipo)) sessions.removeUser("Player",id);
      if("responsaveis".equals(tipo)) sessions.removeUser("ResponsavelJogo",id);
    }
    return Map.of("mensagem","Moderação registrada");
  }

  private SessionStore.User admin(String h){
    SessionStore.User u=sessions.find(AuthController.token(h));
    if(u==null)throw ApiException.unauthorized("Autenticação obrigatória");
    if(!u.type().equals("Administrador"))throw ApiException.forbidden("Ação exclusiva de Administrador");
    return u;
  }
}
