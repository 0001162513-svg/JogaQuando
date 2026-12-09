package com.agendagamer.api.web;

import java.util.List;
import java.util.Map;
import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import com.agendagamer.api.config.SessionStore.User;
import com.agendagamer.api.dto.GameDtos;
import com.agendagamer.api.repository.GameRepository;
import com.agendagamer.api.service.GameService;

/** Publicações, comentários, follows e notícias da comunidade. */
@Controller
public class CommunityPageController {
  private final GameService games;
  private final GameRepository repository;
  private final PageSessionService sessions;
  private final PageViewSupport view;

  public CommunityPageController(GameService games, GameRepository repository,
                                 PageSessionService sessions, PageViewSupport view) {
    this.games = games;
    this.repository = repository;
    this.sessions = sessions;
    this.view = view;
  }

  @PostMapping("/jogos/{id}/seguir")
  public String follow(@PathVariable int id, @RequestParam(defaultValue = "true") boolean seguida,
                       @RequestParam(required = false) String retorno, HttpSession session, RedirectAttributes redirect) {
    boolean atualizado = false;
    try {
      games.follow(sessions.requireRole(session, "Player"), id, new GameDtos.FollowRequest(seguida));
      atualizado = true;
      redirect.addFlashAttribute("mensagem", seguida
          ? "Jogo adicionado aos seus follows." : "Você deixou de seguir este jogo.");
    } catch (RuntimeException exception) {
      redirect.addFlashAttribute("erro", message(exception));
    }
    return redirectTarget(retorno, id, atualizado);
  }

  @PostMapping("/jogos/{id}/reacao")
  public String reactGame(@PathVariable int id, @RequestParam String curtida,
                          @RequestParam(required = false) String retorno, HttpSession session, RedirectAttributes redirect) {
    try { games.react(sessions.requireRole(session, "Player"), id, curtida); }
    catch (RuntimeException exception) { redirect.addFlashAttribute("erro", message(exception)); }
    return redirectTarget(retorno, id);
  }

  @PostMapping("/jogos/{id}/publicacoes")
  public String createPublication(@PathVariable int id,
                                  @RequestParam String nome,
                                  @RequestParam String conteudo,
                                  @RequestParam(required = false) MultipartFile arquivo,
                                  HttpSession session, RedirectAttributes redirect) {
    try {
      games.createPublication(sessions.require(session), id, nome, conteudo, arquivo);
      redirect.addFlashAttribute("mensagem", "Publicação criada.");
    } catch (RuntimeException exception) {
      redirect.addFlashAttribute("erro", message(exception));
    }
    return "redirect:/jogos/" + id;
  }

  @PostMapping("/publicacoes/{id}/comentarios")
  public String createComment(@PathVariable int id,
                              @RequestParam int jogo,
                              @RequestParam String conteudo,
                              @RequestParam(required = false) MultipartFile arquivo,
                              @RequestParam(required = false) String retorno,
                              HttpSession session, RedirectAttributes redirect) {
    try {
      games.createComment(sessions.requireRole(session, "Player"), id, conteudo, arquivo);
      redirect.addFlashAttribute("mensagem", "Comentário publicado.");
    } catch (RuntimeException exception) {
      redirect.addFlashAttribute("erro", message(exception));
    }
    return commentRedirect(retorno, jogo);
  }

  @PostMapping("/comentarios/{id}/reacao")
  public String reactComment(@PathVariable int id, @RequestParam int jogo,
                             @RequestParam String curtida,
                             @RequestParam(required = false) String retorno,
                             HttpSession session, RedirectAttributes redirect) {
    try { games.reactComment(sessions.requireRole(session, "Player"), id, curtida); }
    catch (RuntimeException exception) { redirect.addFlashAttribute("erro", message(exception)); }
    return commentRedirect(retorno, jogo);
  }

  @PostMapping("/comentarios/{id}/editar")
  public String updateComment(@PathVariable int id, @RequestParam int jogo,
                              @RequestParam String conteudo,
                              @RequestParam(required = false) String retorno,
                              HttpSession session, RedirectAttributes redirect) {
    try {
      games.updateComment(sessions.requireRole(session, "Player"), id,
          new GameDtos.CommentRequest(conteudo));
      redirect.addFlashAttribute("mensagem", "Comentário atualizado.");
    } catch (RuntimeException exception) {
      redirect.addFlashAttribute("erro", message(exception));
    }
    return commentRedirect(retorno, jogo);
  }

  @PostMapping("/comentarios/{id}/excluir")
  public String deleteComment(@PathVariable int id, @RequestParam int jogo,
                              @RequestParam(required = false) String retorno,
                              HttpSession session, RedirectAttributes redirect) {
    try {
      games.deleteComment(sessions.requireRole(session, "Player"), id);
      redirect.addFlashAttribute("mensagem", "Comentário removido.");
    } catch (RuntimeException exception) {
      redirect.addFlashAttribute("erro", message(exception));
    }
    return commentRedirect(retorno, jogo);
  }

  @GetMapping("/publicacoes/{id}/editar")
  public String editPublicationForm(@PathVariable int id,
                                    @RequestParam(required = false) String retorno,
                                    HttpSession session, Model model,
                                    RedirectAttributes redirect) {
    try {
      User user = sessions.require(session);
      Map<String,Object> publication = games.myPublications(user).stream()
          .filter(row -> String.valueOf(row.get("idpublicacao")).equals(String.valueOf(id)))
          .findFirst().orElseThrow(() -> new IllegalArgumentException("Publicação não encontrada na sua conta."));
      String safeReturn = safePublicationReturn(retorno, id);
      model.addAttribute("usuario", user);
      model.addAttribute("publicacao", publication);
      model.addAttribute("retorno", safeReturn);
      String activeMenu = safeReturn.startsWith("/jogos/") ? "jogos"
          : (safeReturn.startsWith("/noticias/") && "Player".equals(user.type()) ? "noticias" : "publicacoes");
      model.addAttribute("menuAtivo", activeMenu);
      return "player/publicacao-editar";
    } catch (RuntimeException exception) {
      redirect.addFlashAttribute("erro", message(exception));
      return "redirect:/agenda";
    }
  }

  @PostMapping("/publicacoes/{id}/excluir")
  public String deleteOwnPublication(@PathVariable int id,
                                     @RequestParam(required = false) String retorno,
                                     HttpSession session, RedirectAttributes redirect) {
    try {
      games.deletePublication(sessions.require(session), id);
      redirect.addFlashAttribute("mensagem", "Publicação removida. Ela ficará no histórico temporário por dois meses.");
    } catch (RuntimeException exception) {
      redirect.addFlashAttribute("erro", message(exception));
    }
    return "redirect:" + safeDeletePublicationReturn(retorno, id);
  }

  @PostMapping("/publicacoes/{id}/editar")
  public String updatePublication(@PathVariable int id,
                                  @RequestParam String nome,
                                  @RequestParam String conteudo,
                                  @RequestParam(required = false) String retorno,
                                  HttpSession session, RedirectAttributes redirect) {
    try {
      games.updatePublication(sessions.require(session), id, new GameDtos.PublicationRequest(nome, conteudo));
      redirect.addFlashAttribute("mensagem", "Publicação atualizada.");
    } catch (RuntimeException exception) {
      redirect.addFlashAttribute("erro", message(exception));
    }
    return "redirect:" + safePublicationReturn(retorno, id);
  }

  @GetMapping("/meus-follows")
  public String follows(HttpSession session, Model model) {
    User user = sessions.requireRole(session, "Player");
    model.addAttribute("usuario", user);
    model.addAttribute("jogos", view.prepareGames(repository.followedGames(user.id()), user));
    model.addAttribute("atividade", games.news(user).stream().limit(5).toList());
    return "player/follows";
  }

  /** Lista de publicações dos jogos acompanhados pelo Player. Os comentários ficam na página individual. */
  @GetMapping("/noticias")
  public String news(@RequestParam(name = "autor", required = false, defaultValue = "todos") String autor,
                     @RequestParam(name = "busca", required = false) String busca,
                     HttpSession session, Model model) {
    User user = sessions.requireRole(session, "Player");
    // "responsavel" mantém compatibilidade com links antigos; "player" passa a Todos.
    String authorFilter = switch (autor == null ? "todos" : autor.trim().toLowerCase()) {
      case "dev", "responsavel" -> "dev";
      default -> "todos";
    };
    String search = busca == null ? "" : busca.trim();

    List<Map<String,Object>> posts = games.newsFeed(user).stream()
        .filter(row -> authorFilter.equals("todos")
            || "ResponsavelJogo".equals(row.get("autorTipo")))
        .filter(row -> search.isBlank()
            || matches(row.get("nome"), search)
            || matches(row.get("jogoNome"), search)
            || matches(row.get("autorNome"), search)
            || matches(row.get("autorNickName"), search))
        .map(row -> {
          Map<String,Object> item = PageViewSupport.caseInsensitiveCopy(row);
          item.put("imagemExibicao", PageViewSupport.image(item.get("jogoImagem"), "/assets/icons/game-default.png"));
          item.put("autorImagemExibicao", PageViewSupport.image(item.get("autorImagem"), "/assets/icons/player-default-v2.png"));
          item.put("generoLegivel", PageViewSupport.formatGenres(item.get("genero")));
          return item;
        }).toList();

    model.addAttribute("usuario", user);
    model.addAttribute("totalJogosSeguidos", repository.followedGameCount(user.id()));
    model.addAttribute("publicacoes", posts);
    model.addAttribute("filtroAutor", authorFilter);
    model.addAttribute("busca", search);
    return "player/noticias";
  }

  /** Página dedicada de uma publicação aberta pela listagem de Notícias. */
  @GetMapping("/noticias/{id}")
  public String publicationDetail(@PathVariable int id,
                                  @RequestParam(name = "origem", required = false) String origem,
                                  HttpSession session, Model model, RedirectAttributes redirect) {
    User user = sessions.require(session);
    Map<String,Object> rawPublication;
    if ("Player".equals(user.type())) {
      rawPublication = games.newsFeed(user).stream()
          .filter(row -> String.valueOf(row.get("idpublicacao")).equals(String.valueOf(id)))
          .findFirst().orElse(null);
      // Publicações próprias continuam acessíveis mesmo se o Player deixar de seguir o jogo.
      if (rawPublication == null) {
        rawPublication = games.myPublications(user).stream()
            .filter(row -> String.valueOf(row.get("idpublicacao")).equals(String.valueOf(id)))
            .findFirst().orElse(null);
        if (rawPublication != null) {
          rawPublication = PageViewSupport.caseInsensitiveCopy(rawPublication);
          Map<String,Object> profile = view.profile(user);
          rawPublication.put("autorTipo", "Player");
          rawPublication.put("autorId", user.id());
          rawPublication.put("autorNome", user.name());
          rawPublication.put("autorNickName", user.nickname());
          rawPublication.put("autorImagem", profile.get("imagem"));
          int gameId = PageViewSupport.integer(rawPublication.get("idJogo"));
          Map<String,Object> game = games.one(gameId, user);
          rawPublication.put("jogoImagem", game.get("imagem"));
          rawPublication.put("genero", game.get("genero"));
        }
      }
    } else if ("ResponsavelJogo".equals(user.type())) {
      rawPublication = games.myPublications(user).stream()
          .filter(row -> String.valueOf(row.get("idpublicacao")).equals(String.valueOf(id)))
          .findFirst().orElse(null);
      if (rawPublication != null) {
        rawPublication = PageViewSupport.caseInsensitiveCopy(rawPublication);
        rawPublication.put("autorTipo", "ResponsavelJogo");
        rawPublication.put("autorId", user.id());
        rawPublication.put("autorNome", user.name());
        rawPublication.put("autorNickName", user.nickname());
        rawPublication.put("autorImagem", view.profile(user).get("imagem"));
        int gameId = PageViewSupport.integer(rawPublication.get("idJogo"));
        Map<String,Object> game = games.one(gameId, user);
        rawPublication.put("jogoImagem", game.get("imagem"));
        rawPublication.put("genero", game.get("genero"));
      }
    } else {
      redirect.addFlashAttribute("erro", "Esta publicação não está disponível para este perfil.");
      return "redirect:/agenda";
    }

    if (rawPublication == null) {
      redirect.addFlashAttribute("erro", "Publicação não encontrada ou sem permissão de acesso.");
      return "redirect:" + ("Player".equals(user.type()) ? "/noticias" : "/minhas-publicacoes");
    }

    int gameId = PageViewSupport.integer(rawPublication.get("idJogo"));
    boolean player = "Player".equals(user.type());
    boolean ownList = "minhas".equalsIgnoreCase(origem)
        && user.id() == PageViewSupport.integer(rawPublication.get("autorId"))
        && user.type().equals(rawPublication.get("autorTipo"));
    String backUrl = ownList ? "/minhas-publicacoes" : (player ? "/noticias" : "/minhas-publicacoes");
    String returnUrl = ownList || !player ? "/minhas-publicacoes" : "/noticias/" + id;
    return renderPublicationDetail(rawPublication, user, model, id, gameId,
        ownList || !player ? "publicacoes" : "noticias", backUrl, returnUrl);
  }

  /** A mesma página de discussão também pode ser aberta pela área de publicações do jogo. */
  @GetMapping("/jogos/{jogoId}/publicacoes/{publicacaoId}")
  public String gamePublicationDetail(@PathVariable int jogoId, @PathVariable int publicacaoId,
                                      @RequestParam(name = "autor", required = false, defaultValue = "todos") String autor,
                                      HttpSession session, Model model, RedirectAttributes redirect) {
    User user = sessions.current(session);
    Map<String,Object> game;
    Map<String,Object> rawPublication;
    try {
      game = games.one(jogoId, user);
      rawPublication = games.publications(jogoId, user).stream()
          .filter(row -> String.valueOf(row.get("idpublicacao")).equals(String.valueOf(publicacaoId)))
          .findFirst().orElse(null);
    } catch (RuntimeException exception) {
      redirect.addFlashAttribute("erro", message(exception));
      return "redirect:/jogos";
    }

    if (rawPublication == null) {
      redirect.addFlashAttribute("erro", "Publicação não encontrada para este jogo.");
      return "redirect:/jogos/" + jogoId + "?aba=publicacoes";
    }

    Map<String,Object> publication = PageViewSupport.caseInsensitiveCopy(rawPublication);
    publication.put("jogoNome", game.get("nome"));
    publication.put("jogoImagem", game.get("imagem"));
    publication.put("genero", game.get("genero"));
    String authorFilter = switch (autor == null ? "todos" : autor.trim().toLowerCase(java.util.Locale.ROOT)) {
      case "dev", "desenvolvedor", "responsavel" -> "dev";
      default -> "todos";
    };
    String returnUrl = "/jogos/" + jogoId + "/publicacoes/" + publicacaoId + "?autor=" + authorFilter;
    String backUrl = "/jogos/" + jogoId + "?aba=publicacoes&autor=" + authorFilter;
    return renderPublicationDetail(publication, user, model, publicacaoId, jogoId,
        "jogos", backUrl, returnUrl);
  }

  private String renderPublicationDetail(Map<String,Object> rawPublication, User user, Model model,
                                         int publicationId, int gameId, String activeMenu,
                                         String backUrl, String returnUrl) {
    Map<String,Object> publication = PageViewSupport.caseInsensitiveCopy(rawPublication);
    publication.put("autorImagemExibicao", PageViewSupport.image(publication.get("autorImagem"), "/assets/icons/player-default-v2.png"));
    publication.put("imagemExibicao", PageViewSupport.image(publication.get("jogoImagem"), "/assets/icons/game-default.png"));
    publication.put("generoLegivel", PageViewSupport.formatGenres(publication.get("genero")));
    publication.put("autorTipoLegivel", "ResponsavelJogo".equals(publication.get("autorTipo")) ? "Desenvolvedor" : "Player");

    List<Map<String,Object>> comments = games.comments(publicationId, user).stream().map(row -> {
      Map<String,Object> comment = PageViewSupport.caseInsensitiveCopy(row);
      comment.put("autorImagemExibicao", PageViewSupport.image(comment.get("autorImagem"), "/assets/icons/player-default-v2.png"));
      return comment;
    }).toList();
    publication.put("comentarios", comments);

    boolean player = user != null && "Player".equals(user.type());
    boolean canComment = player && repository.isFollowingPublication(user.id(), publicationId);
    boolean canEdit = user != null && user.id() == PageViewSupport.integer(publication.get("autorId"))
        && user.type().equals(publication.get("autorTipo"));

    model.addAttribute("usuario", user);
    model.addAttribute("publicacao", publication);
    model.addAttribute("podeComentar", canComment);
    model.addAttribute("podeEditarPublicacao", canEdit);
    model.addAttribute("menuAtivo", activeMenu);
    model.addAttribute("urlVoltar", backUrl);
    model.addAttribute("rotuloVoltar", "jogos".equals(activeMenu) ? "Voltar para publicações do jogo"
        : ("noticias".equals(activeMenu) ? "Voltar para Notícias" : "Voltar para Minhas publicações"));
    model.addAttribute("retorno", returnUrl);
    model.addAttribute("jogoId", gameId);
    return "player/publicacao-detalhe";
  }

  @GetMapping("/minhas-publicacoes")
  public String myPublications(HttpSession session, Model model) {
    User user = sessions.require(session);
    model.addAttribute("usuario", user);
    model.addAttribute("publicacoes", games.myPublications(user));
    return "player/minhas-publicacoes";
  }

  private static boolean matches(Object value, String search) {
    return value != null && value.toString().toLowerCase(java.util.Locale.ROOT)
        .contains(search.toLowerCase(java.util.Locale.ROOT));
  }

  private static String commentRedirect(String target, int gameId) {
    if (target != null && target.matches("/noticias/[0-9]+")) return "redirect:" + target;
    if (target != null) {
      java.util.regex.Matcher matcher = java.util.regex.Pattern
          .compile("/jogos/([0-9]+)/publicacoes/([0-9]+)(?:\\?autor=(todos|dev|desenvolvedor|responsavel|player))?").matcher(target);
      if (matcher.matches() && Integer.parseInt(matcher.group(1)) == gameId) return "redirect:" + target;
    }
    return "redirect:/jogos/" + gameId;
  }

  private static String safeDeletePublicationReturn(String target, int publicationId) {
    if (target != null && target.equals("/noticias/" + publicationId)) return "/noticias";
    if ("/minhas-publicacoes".equals(target)) return target;
    if (target != null) {
      java.util.regex.Matcher matcher = java.util.regex.Pattern
          .compile("/jogos/([0-9]+)/publicacoes/" + publicationId + "(?:\\?autor=(todos|dev|desenvolvedor|responsavel|player))?")
          .matcher(target);
      if (matcher.matches()) {
        String autor = matcher.group(2) == null ? "todos" : matcher.group(2);
        return "/jogos/" + matcher.group(1) + "?aba=publicacoes&autor=" + autor;
      }
    }
    return "/minhas-publicacoes";
  }

  private static String safePublicationReturn(String target, int publicationId) {
    if (target != null && target.matches("/noticias/[0-9]+")
        && target.equals("/noticias/" + publicationId)) return target;
    if (target != null && target.matches("/jogos/[0-9]+/publicacoes/" + publicationId
        + "(?:\\?autor=(?:todos|dev|desenvolvedor|responsavel|player))?")) return target;
    if ("/noticias".equals(target) || "/minhas-publicacoes".equals(target)) return target;
    return "/noticias/" + publicationId;
  }

  private static String redirectTarget(String target, int gameId) {
    return redirectTarget(target, gameId, false);
  }

  private static String redirectTarget(String target, int gameId, boolean sincronizarNoticias) {
    String destino;
    if (target == null || target.isBlank()) destino = "/jogos/" + gameId;
    else if (target.equals("/agenda") || target.equals("/jogos") || target.equals("/meus-follows")) destino = target;
    else destino = "/jogos/" + gameId;

    // Seguir/deixar de seguir não deve transformar publicações antigas em alertas novos.
    if (sincronizarNoticias) destino += destino.contains("?") ? "&syncNews=1" : "?syncNews=1";
    return "redirect:" + destino;
  }

  private static String message(RuntimeException exception) {
    if (exception instanceof org.springframework.web.server.ResponseStatusException status
        && status.getReason() != null) return status.getReason();
    return exception.getMessage() == null ? "Não foi possível concluir a operação." : exception.getMessage();
  }
}
