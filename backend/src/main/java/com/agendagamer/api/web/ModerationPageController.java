package com.agendagamer.api.web;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.LinkedHashMap;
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
import com.agendagamer.api.service.GameService;
import com.agendagamer.api.service.ModerationService;
import com.agendagamer.api.service.ReportService;

@Controller
public class ModerationPageController {
  private final PageSessionService sessions;
  private final ModerationService moderation;
  private final GameService games;
  private final PageViewSupport view;
  private final ReportService reports;

  public ModerationPageController(PageSessionService sessions, ModerationService moderation, GameService games, PageViewSupport view, ReportService reports) {
    this.sessions = sessions;
    this.moderation = moderation;
    this.games = games;
    this.view = view;
    this.reports = reports;
  }

  @GetMapping("/administrador/moderacao")
  public String moderation(@RequestParam(defaultValue = "players") String tipo,
                           HttpSession session, Model model) {
    User user = sessions.requireRole(session, "Administrador");
    model.addAttribute("usuario", user);
    model.addAttribute("tipo", tipo);
    Map<String,Integer> counts = new LinkedHashMap<>();
    for (String category : List.of("players", "responsaveis", "publicacoes", "comentarios", "jogos")) {
      counts.put(category, moderation.list(user, category).size());
    }
    List<Map<String,Object>> history = moderation.history(user).stream()
        .map(PageViewSupport::caseInsensitiveCopy).toList();
    counts.put("historico", history.size());
    List<Map<String,Object>> reportRows = reports.listForAdmin(user).stream()
        .map(PageViewSupport::caseInsensitiveCopy).toList();
    counts.put("denuncias", (int) reportRows.stream().filter(row -> "pendente".equals(String.valueOf(row.get("estado")))).count());
    model.addAttribute("contagens", counts);
    if ("historico".equals(tipo)) {
      model.addAttribute("historico", history);
    } else if ("denuncias".equals(tipo)) {
      model.addAttribute("denuncias", reportRows);
    } else {
      model.addAttribute("registros", moderation.list(user, tipo).stream()
          .map(PageViewSupport::caseInsensitiveCopy).toList());
    }
    return "admin/moderacao";
  }

  @PostMapping("/administrador/moderacao/{tipo}/{id}")
  public String moderate(@PathVariable String tipo, @PathVariable int id,
                         @RequestParam String justificativa,
                         HttpSession session, RedirectAttributes redirect) {
    try {
      moderation.update(sessions.requireRole(session, "Administrador"), tipo, id,
          new GameDtos.ModerationRequest("desativo", justificativa));
      redirect.addFlashAttribute("mensagem", "Moderação registrada. O registro será eliminado definitivamente após dois meses.");
    } catch (RuntimeException exception) { redirect.addFlashAttribute("erro", message(exception)); }
    return "redirect:/administrador/moderacao?tipo=" + tipo;
  }

  @GetMapping("/administrador/jogos/{id}/editar")
  public String editGame(@PathVariable int id, HttpSession session, Model model,
                         RedirectAttributes redirect) {
    try {
      User user = sessions.requireRole(session, "Administrador");
      model.addAttribute("usuario", user);
      model.addAttribute("jogo", view.prepareGames(List.of(games.one(id, user)), user).getFirst());
      model.addAttribute("generos", List.of("Ação", "Romance", "Drama", "Shooter", "Role playing", "Moba", "outro"));
      model.addAttribute("modo", "admin");
      return "admin/jogo-editar";
    } catch (RuntimeException exception) {
      redirect.addFlashAttribute("erro", message(exception));
      return "redirect:/administrador/moderacao?tipo=jogos";
    }
  }

  @PostMapping("/administrador/jogos/{id}/editar")
  public String updateGame(@PathVariable int id,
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
      User user = sessions.requireRole(session, "Administrador");
      Object price = preco == null || preco.isBlank() ? null : new BigDecimal(preco);
      games.updateGameAsAdmin(user, id, new GameDtos.GameRequest(nome, distribuidora,
          dataLancamento, generos, classificacaoAdulta, price, null, descricao));
      if (imagem != null && !imagem.isEmpty()) games.updateGameImageAsAdmin(user, id, imagem);
      redirect.addFlashAttribute("mensagem", "Jogo atualizado pelo administrador.");
      return "redirect:/jogos/" + id;
    } catch (RuntimeException exception) {
      redirect.addFlashAttribute("erro", message(exception));
      return "redirect:/administrador/jogos/" + id + "/editar";
    }
  }

  private static String message(RuntimeException exception) {
    if (exception instanceof org.springframework.web.server.ResponseStatusException status && status.getReason() != null) return status.getReason();
    return exception.getMessage() == null ? "Não foi possível concluir a operação." : exception.getMessage();
  }
}
