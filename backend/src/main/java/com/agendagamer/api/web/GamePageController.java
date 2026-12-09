package com.agendagamer.api.web;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import com.agendagamer.api.config.SessionStore.User;
import com.agendagamer.api.repository.GameRepository;
import com.agendagamer.api.service.GameService;

/** Páginas do catálogo e detalhes individuais dos jogos. */
@Controller
public class GamePageController {
  private final GameService games;
  private final GameRepository repository;
  private final PageSessionService sessions;
  private final PageViewSupport view;

  public GamePageController(GameService games, GameRepository repository,
                            PageSessionService sessions, PageViewSupport view) {
    this.games = games;
    this.repository = repository;
    this.sessions = sessions;
    this.view = view;
  }

  private static final List<String> GENRES = List.of(
      "Ação", "Romance", "Drama", "Shooter", "Role playing", "Moba", "outro");

  @GetMapping("/jogos")
  public String catalog(@RequestParam(required = false) String genero,
                        @RequestParam(required = false) String busca,
                        HttpSession session, Model model) {
    User user = sessions.current(session);
    String selectedGenre = genero != null && GENRES.contains(genero) ? genero : "";
    String search = busca == null ? "" : busca.trim();

    List<Map<String,Object>> filtered = games.all(user).stream()
        .filter(game -> selectedGenre.isBlank() || containsGenre(game.get("genero"), selectedGenre))
        .filter(game -> search.isBlank() || containsIgnoreCase(game.get("nome"), search))
        .toList();

    model.addAttribute("usuario", user);
    model.addAttribute("jogos", view.prepareGames(filtered, user));
    model.addAttribute("generosFiltro", GENRES);
    model.addAttribute("generoSelecionado", selectedGenre);
    model.addAttribute("busca", search);
    return "player/jogos";
  }

  private static boolean containsGenre(Object rawGenres, String selected) {
    if (rawGenres == null) return false;
    if (rawGenres instanceof Iterable<?> values) {
      for (Object value : values) if (value != null && selected.equals(value.toString().trim())) return true;
      return false;
    }
    for (String genre : rawGenres.toString().split(",")) {
      if (selected.equals(genre.trim())) return true;
    }
    return false;
  }

  private static boolean containsIgnoreCase(Object value, String search) {
    return value != null && value.toString().toLowerCase(java.util.Locale.ROOT)
        .contains(search.toLowerCase(java.util.Locale.ROOT));
  }

  @GetMapping("/jogos/{id}")
  public String detail(@PathVariable int id,
                       @RequestParam(defaultValue = "publicacoes") String aba,
                       @RequestParam(name = "autor", required = false, defaultValue = "todos") String autor,
                       HttpSession session, Model model) {
    User user = sessions.current(session);
    Map<String,Object> rawGame = games.one(id, user);
    Map<String,Object> game = view.prepareGames(List.of(rawGame), user).getFirst();
    boolean followed = user != null && "Player".equals(user.type()) && repository.isFollowing(user.id(), id);
    // Mantém os nomes antigos de filtro aceitos por links já compartilhados.
    String authorFilter = switch (autor == null ? "todos" : autor.trim().toLowerCase(java.util.Locale.ROOT)) {
      case "dev", "desenvolvedor", "responsavel" -> "dev";
      default -> "todos";
    };
    List<Map<String,Object>> publications = new ArrayList<>();

    for (Map<String,Object> row : games.publications(id, user)) {
      String authorType = String.valueOf(row.get("autorTipo"));
      if ("dev".equals(authorFilter) && !"ResponsavelJogo".equals(authorType)) continue;
      Map<String,Object> publication = PageViewSupport.caseInsensitiveCopy(row);
      publication.put("autorImagemExibicao", PageViewSupport.image(publication.get("autorImagem"), "/assets/icons/player-default-v2.png"));
      publication.put("imagemExibicao", PageViewSupport.image(publication.get("jogoImagem"),
          String.valueOf(game.get("imagemExibicao"))));
      publication.put("generoLegivel", PageViewSupport.formatGenres(publication.get("genero")));
      publication.put("autorTipoLegivel", "ResponsavelJogo".equals(authorType) ? "Desenvolvedor" : "Player");
      publication.put("anexoPresente", publication.get("caminhoArquivo") != null
          && !publication.get("caminhoArquivo").toString().isBlank());
      publications.add(publication);
    }

    model.addAttribute("usuario", user);
    model.addAttribute("notificacoesAtivas", user != null && "Player".equals(user.type())
        && PageViewSupport.truthy(view.profile(user).get("notificacoesApp")));
    model.addAttribute("jogo", game);
    model.addAttribute("seguido", followed);
    model.addAttribute("aba", aba);
    model.addAttribute("filtroAutor", authorFilter);
    model.addAttribute("publicacoes", publications);
    model.addAttribute("listaSeguidores", games.followers(id, user).stream().map(row -> {
      Map<String,Object> follower = PageViewSupport.caseInsensitiveCopy(row);
      follower.put("imagemExibicao", PageViewSupport.image(row.get("imagem"), "/assets/icons/player-default-v2.png"));
      return follower;
    }).toList());
    model.addAttribute("podePublicar", user != null && (("Player".equals(user.type()) && followed)
        || ("ResponsavelJogo".equals(user.type()) && repository.ownsGame(id, user.id()))));
    return "player/jogo-detalhe";
  }
}
