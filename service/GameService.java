package com.agendagamer.api.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import com.agendagamer.api.config.SessionStore.User;
import com.agendagamer.api.dto.GameDtos;
import com.agendagamer.api.exception.ApiException;
import com.agendagamer.api.repository.GameRepository;
import com.agendagamer.api.repository.UserRepository;
import com.agendagamer.api.service.AgePolicy;

@Service
public class GameService {
  private final GameRepository games;
  private final UploadStorageService uploads;
  private final UserRepository users;
  private static final Set<String> GENRES = Set.of("Ação", "Romance", "Drama", "Shooter", "Role playing", "Moba", "outro");
  private static final Set<String> POST_FILE_TYPES = Set.of(".jpg", ".jpeg", ".png", ".mp4");
  private static final Set<String> IMAGE_FILE_TYPES = Set.of(".jpg", ".jpeg", ".png");

  public GameService(GameRepository games, UploadStorageService uploads, UserRepository users) {
    this.games = games;
    this.uploads = uploads;
    this.users = users;
  }
  public List<Map<String,Object>> all(User user){
    List<Map<String,Object>> result=games.activeGames();
    if(user==null || !user.type().equals("Player")) return result;
    return result.stream().filter(game -> canPlayerViewGame(user,game)).toList();
  }

  public Map<String,Object> one(int id){ return one(id,null); }
  public Map<String,Object> one(int id,User user){
    Map<String,Object> game=games.findActive(id);
    if(game==null || !canPlayerViewGame(user,game)) throw new ApiException(HttpStatus.NOT_FOUND,"Jogo não encontrado");
    return game;
  }

  public List<Map<String,Object>> followers(int id,User user){one(id,user);return games.followers(id);}

  public List<Map<String,Object>> agenda(User u,LocalDate start,LocalDate end){
    if(u==null) throw ApiException.unauthorized("Autenticação obrigatória");
    if(start==null||end==null||end.isBefore(start)) throw ApiException.badRequest("Período da agenda inválido");
    LocalDate today=LocalDate.now(ZoneId.of("America/Sao_Paulo"));
    if(u.type().equals("Player")) {
      int age=u.birthDate()==null?AgePolicy.MIN_AGE:AgePolicy.age(u.birthDate());
      if (!AgePolicy.isValidAge(age)) throw ApiException.forbidden("Sua idade não permite acessar a agenda de jogos.");
      return games.agenda(u.id(),start,end,today,age);
    }
    if(u.type().equals("ResponsavelJogo") || u.type().equals("Administrador")) {
      return games.agendaAllForResponsible(start,end,today);
    }
    throw ApiException.forbidden("A agenda não está disponível para este perfil.");
  }

  private static boolean canPlayerViewGame(User user,Map<String,Object> game){
    if(user==null || !user.type().equals("Player")) return true;
    int age=user.birthDate()==null?AgePolicy.MIN_AGE:AgePolicy.age(user.birthDate());
    String rating=String.valueOf(game.getOrDefault("classificacaoAdulta","14+"));
    return AgePolicy.canViewRating(rating,age);
  }

  private static void requireGameVisibility(User user,Map<String,Object> game){
    if(game==null || !canPlayerViewGame(user,game)) throw new ApiException(HttpStatus.NOT_FOUND,"Conteúdo não encontrado");
  }

  public List<Map<String,Object>> news(User u){
    player(u);
    int age=u.birthDate()==null?AgePolicy.MIN_AGE:AgePolicy.age(u.birthDate());
    if (!AgePolicy.isValidAge(age)) throw ApiException.forbidden("Sua idade não permite acessar as notícias.");
    return games.newsForPlayer(u.id(),age);
  }

  /** Feed da página Notícias, incluindo as publicações do próprio Player. */
  public List<Map<String,Object>> newsFeed(User u){
    player(u);
    int age=u.birthDate()==null?AgePolicy.MIN_AGE:AgePolicy.age(u.birthDate());
    if (!AgePolicy.isValidAge(age)) throw ApiException.forbidden("Sua idade não permite acessar as notícias.");
    return games.newsFeedForPlayer(u.id(),age);
  }

  public void follow(User u,int id,GameDtos.FollowRequest r){player(u);requireVerifiedEmail(u);one(id,u);games.follow(u.id(),id,r.seguida());}
  public void react(User u,int id,String reaction){player(u);requireVerifiedEmail(u);if(reaction!=null&&!reaction.isBlank()&&!reaction.equals("like")&&!reaction.equals("deslike"))throw ApiException.badRequest("Reação inválida");one(id,u);games.react(u.id(),id,reaction);}
  public List<Map<String,Object>> comments(int publication,User user){
    if(!games.publicationExistsActive(publication)) throw new ApiException(HttpStatus.NOT_FOUND,"Publicação não encontrada");
    requireGameVisibility(user,games.gameForPublication(publication));
    int playerId=user!=null&&user.type().equals("Player")?user.id():-1;
    return games.comments(publication,playerId);
  }
  public void reactComment(User u,int id,String reaction){
    player(u);
    requireVerifiedEmail(u);
    if(reaction!=null&&!reaction.isBlank()&&!reaction.equals("like")&&!reaction.equals("deslike"))throw ApiException.badRequest("Reação inválida");
    requireGameVisibility(u,games.gameForComment(id));
    games.reactComment(u.id(),id,reaction);
  }
  public List<Map<String,Object>> publications(int id,User user){one(id,user);return games.publications(id);}

  public int createGame(User u,GameDtos.GameRequest r){
    responsible(u); List<String> genres=validateGame(r);
    return games.createGame(r.nome().trim(),r.distribuidora(),LocalDate.parse(r.dataLancamento()),String.join(",",genres),r.classificacaoAdulta(),r.preco(),r.imagem(),r.descricao(),u.id());
  }
  public void updateGame(User u,int id,GameDtos.GameRequest r){
    responsible(u); List<String> genres=validateGame(r);
    if(!games.ownsGame(id,u.id())) throw new ApiException(HttpStatus.NOT_FOUND,"Jogo não encontrado na sua conta");
    if(games.updateGame(id,u.id(),r.nome().trim(),r.distribuidora(),LocalDate.parse(r.dataLancamento()),String.join(",",genres),r.classificacaoAdulta(),r.preco(),r.descricao())==0)
      throw new ApiException(HttpStatus.NOT_FOUND,"Jogo não encontrado na sua conta");
  }
  public void updateGameImage(User u,int id,MultipartFile file){
    responsible(u);
    if(file==null||file.isEmpty()) throw ApiException.badRequest("Escolha uma imagem para o jogo");
    if(!games.ownsGame(id,u.id())) throw new ApiException(HttpStatus.NOT_FOUND,"Jogo não encontrado na sua conta");
    String oldImage=games.gameImage(id);
    String path=uploads.store(file,IMAGE_FILE_TYPES);
    if(games.updateGameImage(id,u.id(),path)==0){uploads.delete(path);throw new ApiException(HttpStatus.NOT_FOUND,"Jogo não encontrado na sua conta");}
    if(oldImage!=null&&!oldImage.equals(path)) uploads.delete(oldImage);
  }
  public void updateGameAsAdmin(User u,int id,GameDtos.GameRequest r){
    administrator(u);
    List<String> genres=validateGame(r);
    if(games.findActive(id)==null) throw new ApiException(HttpStatus.NOT_FOUND,"Jogo não encontrado");
    if(games.updateGameAsAdmin(id,r.nome().trim(),r.distribuidora(),LocalDate.parse(r.dataLancamento()),String.join(",",genres),r.classificacaoAdulta(),r.preco(),r.descricao())==0)
      throw new ApiException(HttpStatus.NOT_FOUND,"Jogo não encontrado");
  }
  public void updateGameImageAsAdmin(User u,int id,MultipartFile file){
    administrator(u);
    if(file==null||file.isEmpty()) throw ApiException.badRequest("Escolha uma imagem para o jogo");
    if(games.findActive(id)==null) throw new ApiException(HttpStatus.NOT_FOUND,"Jogo não encontrado");
    String oldImage=games.gameImage(id);
    String path=uploads.store(file,IMAGE_FILE_TYPES);
    if(games.updateGameImageAsAdmin(id,path)==0){uploads.delete(path);throw new ApiException(HttpStatus.NOT_FOUND,"Jogo não encontrado");}
    if(oldImage!=null&&!oldImage.equals(path)) uploads.delete(oldImage);
  }
  private static List<String> validateGame(GameDtos.GameRequest r){
    if(r==null||r.nome()==null||r.nome().isBlank()||r.nome().length()>400) throw ApiException.badRequest("Informe um nome de jogo válido (até 400 caracteres)");
    if(r.dataLancamento()==null||r.dataLancamento().isBlank()) throw ApiException.badRequest("Informe a data de lançamento");
    try { LocalDate.parse(r.dataLancamento()); } catch(Exception e) { throw ApiException.badRequest("Data de lançamento inválida"); }
    List<String> genres=normalizeGenres(r.genero());
    if(genres.isEmpty()) throw ApiException.badRequest("Selecione pelo menos um gênero");
    for(String genre:genres) if(!GENRES.contains(genre)) throw ApiException.badRequest("Gênero inválido: " + genre);
    if(r.classificacaoAdulta()==null || !Set.of("14+", "16+", "18+").contains(r.classificacaoAdulta())) throw ApiException.badRequest("Selecione uma classificação: 14+, 16+ ou 18+.");
    if(r.preco()!=null&&!r.preco().toString().isBlank()){
      try { if(new BigDecimal(r.preco().toString()).compareTo(BigDecimal.ZERO)<0) throw ApiException.badRequest("O preço não pode ser negativo"); }
      catch(NumberFormatException e){ throw ApiException.badRequest("Preço inválido"); }
    }
    if(r.distribuidora()!=null&&r.distribuidora().length()>400) throw ApiException.badRequest("Nome da distribuidora muito longo");
    if(r.imagem()!=null&&r.imagem().length()>500) throw ApiException.badRequest("Caminho da imagem muito longo");
    return genres;
  }
  private static List<String> normalizeGenres(Object value){
    LinkedHashSet<String> result=new LinkedHashSet<>();
    if(value instanceof List<?> list){for(Object item:list) if(item!=null&&!item.toString().isBlank()) result.add(item.toString().trim());}
    else if(value instanceof String text){for(String item:text.split(",")) if(!item.isBlank()) result.add(item.trim());}
    return new ArrayList<>(result);
  }

  public List<Map<String,Object>> myPublications(User u){
    if(u==null) throw ApiException.unauthorized("Autenticação obrigatória");
    if(u.type().equals("Player")) {
      int age=u.birthDate()==null?AgePolicy.MIN_AGE:AgePolicy.age(u.birthDate());
      if (!AgePolicy.isValidAge(age)) throw ApiException.forbidden("Sua idade não permite acessar suas publicações.");
      return games.myPublicationsPlayer(u.id()).stream().filter(item -> AgePolicy.canViewRating(
          String.valueOf(item.get("classificacaoAdulta")), age)).toList();
    }
    if(u.type().equals("ResponsavelJogo")) return games.myPublicationsResponsible(u.id());
    throw ApiException.forbidden("Minhas publicações está disponível para Players e Responsáveis.");
  }
  public void updatePublication(User u,int id,GameDtos.PublicationRequest r){
    if(u==null) throw ApiException.unauthorized("Autenticação obrigatória");
    requireVerifiedEmail(u);
    if(r==null||r.nome()==null||r.nome().isBlank()||r.conteudo()==null||r.conteudo().isBlank())
      throw ApiException.badRequest("Informe título e texto da publicação.");
    if(r.nome().trim().length()>300||r.conteudo().trim().length()>500)
      throw ApiException.badRequest("O título aceita até 300 caracteres e o texto até 500.");
    int updated;
    if(u.type().equals("Player")) {
      requireGameVisibility(u,games.gameForPublication(id));
      updated=games.updatePublicationPlayer(id,u.id(),r.nome().trim(),r.conteudo().trim());
    }
    else if(u.type().equals("ResponsavelJogo")) updated=games.updatePublicationResponsible(id,u.id(),r.nome().trim(),r.conteudo().trim());
    else throw ApiException.forbidden("Somente o autor pode editar sua publicação.");
    if(updated==0) throw new ApiException(HttpStatus.NOT_FOUND,"Publicação não encontrada na sua conta.");
  }

  public void createPublication(User u,int game,GameDtos.PublicationRequest r){
    createPublication(u,game,r.nome(),r.conteudo(),null);
  }
  public void createPublication(User u,int game,String title,String content,MultipartFile file){
    if(title==null||title.isBlank()||content==null||content.isBlank()||title.length()>300||content.length()>500) throw ApiException.badRequest("A publicação precisa ter título (até 300 caracteres) e texto (até 500 caracteres)");
    if(u==null) throw ApiException.forbidden("Autenticação obrigatória");
    requireVerifiedEmail(u);
    if(u.type().equals("ResponsavelJogo")) {
      if(!games.ownsGame(game,u.id())) throw ApiException.forbidden("Você só pode publicar nos seus próprios jogos");
    } else if(u.type().equals("Player")) {
      one(game,u);
      if(!games.isFollowing(u.id(),game)) throw ApiException.forbidden("Siga este jogo antes de criar uma publicação");
    } else {
      throw ApiException.forbidden("Ação permitida somente para Player ou Responsável");
    }
    String path=uploads.store(file,POST_FILE_TYPES);
    try {
      Integer responsibleId=u.type().equals("ResponsavelJogo")?u.id():null;
      Integer playerId=u.type().equals("Player")?u.id():null;
      games.createPublication(title.trim(),content.trim(),path,game,responsibleId,playerId);
    } catch(RuntimeException ex){uploads.delete(path);throw ex;}
  }
  public void createComment(User u,int publication,GameDtos.CommentRequest r){createComment(u,publication,r==null?null:r.conteudo(),null);}
  public void createComment(User u,int publication,String content,MultipartFile file){
    player(u);
    requireVerifiedEmail(u);
    if(content==null||content.isBlank()||content.length()>500) throw ApiException.badRequest("Escreva um comentário de até 500 caracteres");
    if(!games.publicationExistsActive(publication)) throw new ApiException(HttpStatus.NOT_FOUND,"Publicação não encontrada ou indisponível");
    requireGameVisibility(u,games.gameForPublication(publication));
    if(!games.isFollowingPublication(u.id(),publication)) throw ApiException.forbidden("Você precisa seguir o jogo para comentar nesta publicação");
    String path=uploads.store(file,POST_FILE_TYPES);
    try{games.createComment(content.trim(),path,publication,u.id());}
    catch(RuntimeException ex){uploads.delete(path);throw ex;}
  }
  public void updateComment(User u,int id,GameDtos.CommentRequest r){
    player(u);
    requireVerifiedEmail(u);
    String content=r==null?null:r.conteudo();
    if(content==null||content.isBlank()||content.trim().length()>500) throw ApiException.badRequest("O comentário precisa ter entre 1 e 500 caracteres");
    requireGameVisibility(u,games.gameForComment(id));
    if(games.updateComment(id,u.id(),content.trim())==0) throw new ApiException(HttpStatus.NOT_FOUND,"Comentário não encontrado na sua conta");
  }
  public void deleteComment(User u,int id){
    player(u);
    requireVerifiedEmail(u);
    requireGameVisibility(u,games.gameForComment(id));
    if(games.deleteComment(id,u.id())==0)throw new ApiException(HttpStatus.NOT_FOUND,"Comentário não encontrado");
  }
  public void deleteGame(User u,int id){responsible(u);if(games.deleteGame(id,u.id())==0)throw new ApiException(HttpStatus.NOT_FOUND,"Jogo não encontrado na sua conta");}
  public List<Map<String,Object>> pendingModerationNotices(User u) {
    responsible(u);
    return games.pendingModerationNotices(u.id());
  }
  public void acknowledgeModerationNotice(User u, int gameId) {
    responsible(u);
    if (games.acknowledgeModerationNotice(gameId, u.id()) == 0) {
      throw new ApiException(HttpStatus.NOT_FOUND, "Aviso de moderação não encontrado.");
    }
  }
  public void deletePublication(User u, int publicationId) {
    if (u == null) throw ApiException.unauthorized("Autenticação obrigatória");
    requireVerifiedEmail(u);
    String ownerColumn = switch (u.type()) {
      case "Player" -> "idPlayer";
      case "ResponsavelJogo" -> "idResponsavelJogo";
      default -> throw ApiException.forbidden("Somente o autor pode excluir a própria publicação.");
    };
    if (games.deletePublication(publicationId, ownerColumn, u.id()) == 0) {
      throw new ApiException(HttpStatus.NOT_FOUND, "Publicação não encontrada na sua conta.");
    }
  }
  private void requireVerifiedEmail(User user) {
    if (user == null) throw ApiException.unauthorized("Autenticação obrigatória");
    if (!users.isEmailVerified(user.type(), user.id())) {
      throw ApiException.forbidden("Confirme seu e-mail em Meu perfil para seguir jogos, curtir, comentar ou publicar.");
    }
  }

  private static void player(User u){if(u==null||!u.type().equals("Player"))throw ApiException.forbidden("Ação exclusiva de Player");}
  private static void responsible(User u){if(u==null||!u.type().equals("ResponsavelJogo"))throw ApiException.forbidden("Ação exclusiva de Responsável");}
  private static void administrator(User u){if(u==null||!u.type().equals("Administrador"))throw ApiException.forbidden("Ação exclusiva de Administrador");}
}
