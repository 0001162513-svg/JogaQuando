package com.agendagamer.api.controller;

import java.util.Map;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import com.agendagamer.api.config.SessionStore;
import com.agendagamer.api.dto.GameDtos;
import com.agendagamer.api.exception.ApiException;
import com.agendagamer.api.service.GameService;

@RestController
@RequestMapping("/api/responsavel")
public class ResponsibleController {
  private final GameService games; private final SessionStore sessions;
  public ResponsibleController(GameService games,SessionStore sessions){this.games=games;this.sessions=sessions;}
  @PostMapping("/jogos") public Map<String,Object> createGame(@RequestHeader("Authorization") String h,@RequestBody GameDtos.GameRequest r){int id=games.createGame(owner(h),r);return Map.of("mensagem","Jogo criado","idJogo",id);}
  @PutMapping("/jogos/{id}") public Map<String,String> updateGame(@RequestHeader("Authorization") String h,@PathVariable int id,@RequestBody GameDtos.GameRequest r){games.updateGame(owner(h),id,r);return Map.of("mensagem","Jogo atualizado");}
  @PostMapping(value="/jogos/{id}/imagem", consumes=MediaType.MULTIPART_FORM_DATA_VALUE)
  public Map<String,String> uploadGameImage(@RequestHeader("Authorization") String h,@PathVariable int id,@RequestPart("arquivo") MultipartFile file){games.updateGameImage(owner(h),id,file);return Map.of("mensagem","Imagem do jogo atualizada");}
  @PostMapping("/jogos/{id}/publicacoes") public Map<String,String> createPublication(@RequestHeader("Authorization") String h,@PathVariable int id,@RequestBody GameDtos.PublicationRequest r){games.createPublication(owner(h),id,r);return Map.of("mensagem","Publicação criada");}
  @DeleteMapping("/jogos/{id}") public Map<String,String> deleteGame(@RequestHeader("Authorization") String h,@PathVariable int id){games.deleteGame(owner(h),id);return Map.of("mensagem","Jogo excluído");}
  @DeleteMapping("/publicacoes/{id}") public Map<String,String> deletePublication(@RequestHeader("Authorization") String h,@PathVariable int id){games.deletePublication(owner(h),id);return Map.of("mensagem","Publicação excluída");}
  @GetMapping("/moderacao-pendencias") public Object moderationNotices(@RequestHeader("Authorization") String h){return games.pendingModerationNotices(owner(h));}
  @PostMapping("/moderacao-pendencias/{id}/confirmar") public Map<String,String> acknowledgeModeration(@RequestHeader("Authorization") String h,@PathVariable int id){games.acknowledgeModerationNotice(owner(h),id);return Map.of("mensagem","Aviso confirmado");}
  private SessionStore.User owner(String h){SessionStore.User u=sessions.find(AuthController.token(h));if(u==null)throw ApiException.unauthorized("Autenticação obrigatória");if(!u.type().equals("ResponsavelJogo"))throw ApiException.forbidden("Ação exclusiva de Responsável");return u;}
}
