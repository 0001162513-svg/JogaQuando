package com.agendagamer.api.web;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.HashMap;
import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Controller;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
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

@Controller
public class ResponsiblePageController {
  private static final Logger log = LoggerFactory.getLogger(ResponsiblePageController.class);
  private final PageSessionService sessions;
  private final PageViewSupport view;
  private final GameService games;
  private final GameRepository repository;

  public ResponsiblePageController(PageSessionService sessions, PageViewSupport view,
                                   GameService games, GameRepository repository) {
    this.sessions = sessions;
    this.view = view;
    this.games = games;
    this.repository = repository;
  }

  @GetMapping("/responsavel/meus-jogos")
  public String myGames(HttpSession session, Model model) {
    User user = sessions.requireRole(session, "ResponsavelJogo");
    List<Map<String,Object>> mine = games.all(user).stream()
        .filter(row -> Integer.parseInt(String.valueOf(row.get("idResponsavelJogo"))) == user.id()).toList();
    model.addAttribute("usuario", user);
    model.addAttribute("jogos", view.prepareGames(mine, user));
    model.addAttribute("totalSeguidores", mine.stream().mapToInt(row -> ((Number) row.getOrDefault("numeroSeguidores", 0)).intValue()).sum());
    model.addAttribute("totalPublicacoes", games.myPublications(user).size());
    model.addAttribute("avisos", games.pendingModerationNotices(user));
    return "responsavel/meus-jogos";
  }

  @GetMapping("/responsavel/jogos/novo")
  public String newGame(HttpSession session, Model model) {
    User user = sessions.requireRole(session, "ResponsavelJogo");
    model.addAttribute("usuario", user);

    // O template acessa todos esses campos inclusive no cadastro de um jogo novo.
    // Inicializar o mapa completo evita erro do Thymeleaf ao tentar ler uma chave ausente.
    Map<String, Object> jogoNovo = new HashMap<>();
    jogoNovo.put("idJogo", null);
    jogoNovo.put("nome", "");
    jogoNovo.put("distribuidora", "");
    jogoNovo.put("dataLancamentoIso", "");
    jogoNovo.put("genero", "Ação");
    jogoNovo.put("classificacaoAdulta", "14+");
    jogoNovo.put("preco", null);
    jogoNovo.put("descricao", "");
    jogoNovo.put("imagem", null);
    model.addAttribute("jogo", jogoNovo);
    model.addAttribute("generos", List.of("Ação", "Romance", "Drama", "Shooter", "Role playing", "Moba", "outro"));
    model.addAttribute("modo", "novo");
    return "responsavel/jogo-formulario";
  }

  @GetMapping("/responsavel/jogos/{id}/editar")
  public String editGame(@PathVariable int id, HttpSession session, Model model,
                         RedirectAttributes redirect) {
    try {
      User user = sessions.requireRole(session, "ResponsavelJogo");
      Map<String,Object> game = games.one(id, user);
      model.addAttribute("usuario", user);
      model.addAttribute("jogo", view.prepareGames(List.of(game), user).getFirst());
      model.addAttribute("generos", List.of("Ação", "Romance", "Drama", "Shooter", "Role playing", "Moba", "outro"));
      model.addAttribute("modo", "editar");
      return "responsavel/jogo-formulario";
    } catch (RuntimeException exception) {
      redirect.addFlashAttribute("erro", message(exception));
      return "redirect:/responsavel/meus-jogos";
    }
  }

  @PostMapping("/responsavel/jogos/salvar")
  public String saveGame(@RequestParam(required = false) Integer idJogo,
                         @RequestParam String nome,
                         @RequestParam(required = false) String distribuidora,
                         @RequestParam String dataLancamento,
                         @RequestParam(name = "genero", required = false) List<String> generos,
                         @RequestParam String classificacaoAdulta,
                         @RequestParam(required = false) String preco,
                         @RequestParam(required = false) String descricao,
                         @RequestParam(required = false) MultipartFile imagem,
                         HttpSession session, RedirectAttributes redirect) {
    try {
      User user = sessions.requireRole(session, "ResponsavelJogo");
      Object price = preco == null || preco.isBlank() ? null : new BigDecimal(preco.replace(',', '.'));
      GameDtos.GameRequest request = new GameDtos.GameRequest(nome, distribuidora,
          dataLancamento, generos, classificacaoAdulta, price, null, descricao);
      int id;
      if (idJogo == null) {
        id = games.createGame(user, request);
        if (imagem != null && !imagem.isEmpty()) games.updateGameImage(user, id, imagem);
        redirect.addFlashAttribute("mensagem", "Jogo cadastrado.");
      } else {
        games.updateGame(user, idJogo, request);
        if (imagem != null && !imagem.isEmpty()) games.updateGameImage(user, idJogo, imagem);
        id = idJogo;
        redirect.addFlashAttribute("mensagem", "Jogo atualizado.");
      }
      return "redirect:/jogos/" + id;
    } catch (RuntimeException exception) {
      log.error("Falha ao salvar jogo. idJogo={}, usuarioSessao={}", idJogo,
          sessions.current(session) == null ? "sem sessão" : sessions.current(session).id(), exception);
      redirect.addFlashAttribute("erro", message(exception));
      return idJogo == null ? "redirect:/responsavel/jogos/novo" : "redirect:/responsavel/jogos/" + idJogo + "/editar";
    }
  }

  @PostMapping("/responsavel/jogos/{id}/excluir")
  public String deleteGame(@PathVariable int id, HttpSession session, RedirectAttributes redirect) {
    try {
      games.deleteGame(sessions.requireRole(session, "ResponsavelJogo"), id);
      redirect.addFlashAttribute("mensagem", "Jogo removido. Ele permanecerá no histórico temporário por dois meses.");
    } catch (RuntimeException exception) { redirect.addFlashAttribute("erro", message(exception)); }
    return "redirect:/responsavel/meus-jogos";
  }


  @PostMapping("/responsavel/publicacoes/{id}/excluir")
  public String deletePublication(@PathVariable int id, HttpSession session, RedirectAttributes redirect) {
    try {
      games.deletePublication(sessions.requireRole(session, "ResponsavelJogo"), id);
      redirect.addFlashAttribute("mensagem", "Publicação removida. Ela ficará no histórico temporário por dois meses.");
    } catch (RuntimeException exception) { redirect.addFlashAttribute("erro", message(exception)); }
    return "redirect:/minhas-publicacoes";
  }

  @PostMapping("/responsavel/avisos/confirmar")
  public String acknowledgeAll(@RequestParam(name = "ids", required = false) List<Integer> ids,
                               HttpSession session, RedirectAttributes redirect) {
    try {
      User user = sessions.requireRole(session, "ResponsavelJogo");
      if (ids != null) for (Integer id : ids) if (id != null) games.acknowledgeModerationNotice(user, id);
      redirect.addFlashAttribute("mensagem", "Avisos de moderação confirmados.");
    } catch (RuntimeException exception) { redirect.addFlashAttribute("erro", message(exception)); }
    return "redirect:/responsavel/meus-jogos";
  }

  @PostMapping("/responsavel/avisos/{id}/confirmar")
  public String acknowledge(@PathVariable int id, HttpSession session, RedirectAttributes redirect) {
    try {
      games.acknowledgeModerationNotice(sessions.requireRole(session, "ResponsavelJogo"), id);
      redirect.addFlashAttribute("mensagem", "Aviso de moderação confirmado.");
    } catch (RuntimeException exception) { redirect.addFlashAttribute("erro", message(exception)); }
    return "redirect:/responsavel/meus-jogos";
  }

  private static String message(RuntimeException exception) {
    if (exception instanceof org.springframework.web.server.ResponseStatusException status && status.getReason() != null) return status.getReason();
    return exception.getMessage() == null ? "Não foi possível concluir a operação." : exception.getMessage();
  }
}
