package com.agendagamer.api.controller;

import java.time.LocalDate;
import java.util.Map;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import com.agendagamer.api.config.SessionStore;
import com.agendagamer.api.dto.GameDtos;
import com.agendagamer.api.exception.ApiException;
import com.agendagamer.api.service.GameService;

@RestController
@RequestMapping("/api")
public class GameController {
  private final GameService games; private final SessionStore sessions;
  public GameController(GameService games,SessionStore sessions){this.games=games;this.sessions=sessions;}
  @GetMapping("/jogos") public Object games(@RequestHeader(value="Authorization",required=false) String h){return games.all(optionalUser(h));}
  @GetMapping("/jogos/{id}") public Object game(@PathVariable int id,@RequestHeader(value="Authorization",required=false) String h){return games.one(id,optionalUser(h));}
  @GetMapping("/jogos/{id}/seguidores") public Object followers(@PathVariable int id,@RequestHeader(value="Authorization",required=false) String h){return games.followers(id,optionalUser(h));}
  @GetMapping("/agenda") public Object agenda(@RequestHeader("Authorization") String h,@RequestParam String inicio,@RequestParam String fim){return games.agenda(user(h),LocalDate.parse(inicio),LocalDate.parse(fim));}
  @GetMapping("/noticias") public Object news(@RequestHeader("Authorization") String h){return games.news(user(h));}
  @GetMapping("/minhas-publicacoes") public Object myPublications(@RequestHeader("Authorization") String h){return games.myPublications(user(h));}
  @PatchMapping("/publicacoes/{id}") public Map<String,String> updatePublication(@RequestHeader("Authorization") String h,@PathVariable int id,@RequestBody GameDtos.PublicationRequest r){games.updatePublication(user(h),id,r);return Map.of("mensagem","Publicação atualizada");}
  @PostMapping("/jogos/{id}/seguir") public Map<String,String> follow(@RequestHeader("Authorization") String h,@PathVariable int id,@RequestBody GameDtos.FollowRequest r){games.follow(user(h),id,r);return Map.of("mensagem","Follow atualizado");}
  @PostMapping("/jogos/{id}/curtida") public Map<String,String> react(@RequestHeader("Authorization") String h,@PathVariable int id,@RequestBody GameDtos.ReactionRequest r){games.react(user(h),id,r.curtida());return Map.of("mensagem","Reação registrada");}
  @GetMapping("/jogos/{id}/publicacoes") public Object publications(@PathVariable int id,@RequestHeader(value="Authorization",required=false) String h){return games.publications(id,optionalUser(h));}
  @GetMapping("/publicacoes/{id}/comentarios") public Object comments(@PathVariable int id,@RequestHeader(value="Authorization",required=false) String h){return games.comments(id,optionalUser(h));}
  @PostMapping("/comentarios/{id}/curtida") public Map<String,String> reactComment(@RequestHeader("Authorization") String h,@PathVariable int id,@RequestBody GameDtos.ReactionRequest r){games.reactComment(user(h),id,r.curtida());return Map.of("mensagem","Reação atualizada");}

  @PostMapping(value="/publicacoes/{id}/comentarios", consumes=MediaType.APPLICATION_JSON_VALUE)
  public Map<String,String> commentJson(@RequestHeader("Authorization") String h,@PathVariable int id,@RequestBody GameDtos.CommentRequest r){games.createComment(user(h),id,r);return Map.of("mensagem","Comentário criado");}

  @PostMapping(value="/publicacoes/{id}/comentarios", consumes=MediaType.MULTIPART_FORM_DATA_VALUE)
  public Map<String,String> commentWithFile(@RequestHeader("Authorization") String h,@PathVariable int id,
      @RequestParam("conteudo") String content,@RequestPart(value="arquivo",required=false) MultipartFile file){
    games.createComment(user(h),id,content,file);
    return Map.of("mensagem","Comentário criado");
  }

  @PostMapping(value="/jogos/{id}/publicacoes", consumes=MediaType.MULTIPART_FORM_DATA_VALUE)
  public Map<String,String> publicationWithFile(@RequestHeader("Authorization") String h,@PathVariable int id,
      @RequestParam("nome") String title,@RequestParam("conteudo") String content,
      @RequestPart(value="arquivo",required=false) MultipartFile file){
    games.createPublication(user(h),id,title,content,file);
    return Map.of("mensagem","Publicação criada");
  }

  @PatchMapping("/comentarios/{id}") public Map<String,String> updateComment(@RequestHeader("Authorization") String h,@PathVariable int id,@RequestBody GameDtos.CommentRequest r){games.updateComment(user(h),id,r);return Map.of("mensagem","Comentário atualizado");}
  @DeleteMapping("/comentarios/{id}") public Map<String,String> deleteComment(@RequestHeader("Authorization") String h,@PathVariable int id){games.deleteComment(user(h),id);return Map.of("mensagem","Comentário excluído");}
  private SessionStore.User user(String h){SessionStore.User u=sessions.find(AuthController.token(h));if(u==null)throw ApiException.unauthorized("Autenticação obrigatória");return u;}
  private SessionStore.User optionalUser(String h){
    if(h==null||h.isBlank()) return null;
    SessionStore.User u=sessions.find(AuthController.token(h));
    if(u==null) throw ApiException.unauthorized("Sessão inválida. Entre novamente no sistema.");
    return u;
  }
}
