package com.agendagamer.api.web;

import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import com.agendagamer.api.config.SessionStore.User;
import com.agendagamer.api.service.ReportService;

@Controller
public class ReportPageController {
  private final PageSessionService sessions;
  private final ReportService reports;

  public ReportPageController(PageSessionService sessions, ReportService reports) {
    this.sessions = sessions;
    this.reports = reports;
  }

  @PostMapping("/denuncias")
  public String create(@RequestParam String tipoAlvo,
                       @RequestParam int idAlvo,
                       @RequestParam String descricao,
                       @RequestParam(required = false) String retorno,
                       HttpSession session, RedirectAttributes redirect) {
    try {
      User reporter = sessions.require(session);
      reports.create(reporter, tipoAlvo, idAlvo, descricao);
      redirect.addFlashAttribute("mensagem", "Denúncia enviada para análise da equipe de moderação.");
    } catch (RuntimeException exception) {
      redirect.addFlashAttribute("erro", message(exception));
    }
    return "redirect:" + safeReturn(retorno);
  }

  @PostMapping("/administrador/denuncias/{id}/decidir")
  public String decide(@PathVariable int id,
                       @RequestParam String decisao,
                       HttpSession session, RedirectAttributes redirect) {
    try {
      reports.decide(sessions.requireRole(session, "Administrador"), id, decisao);
      redirect.addFlashAttribute("mensagem", "Análise da denúncia registrada.");
    } catch (RuntimeException exception) {
      redirect.addFlashAttribute("erro", message(exception));
    }
    return "redirect:/administrador/moderacao?tipo=denuncias";
  }

  private static String safeReturn(String target) {
    if (target == null || target.isBlank() || target.startsWith("//") || target.contains("..")
        || target.contains("\\") || target.contains("\r") || target.contains("\n")) {
      return "/agenda";
    }
    if (target.equals("/noticias") || target.equals("/minhas-publicacoes") || target.equals("/agenda")) return target;
    if (target.matches("/noticias/[0-9]+")) return target;
    if (target.matches("/jogos/[0-9]+(?:\\?aba=(?:publicacoes|seguidores|sobre)(?:&autor=(?:todos|desenvolvedor|player))?)?")) return target;
    if (target.matches("/jogos/[0-9]+/publicacoes/[0-9]+(?:\\?autor=(?:todos|desenvolvedor|player))?")) return target;
    if (target.matches("/perfil/publico/(?:player|responsavel)/[0-9]+")) return target;
    return "/agenda";
  }

  private static String message(RuntimeException exception) {
    if (exception instanceof org.springframework.web.server.ResponseStatusException status
        && status.getReason() != null) return status.getReason();
    return exception.getMessage() == null ? "Não foi possível enviar a denúncia." : exception.getMessage();
  }
}
