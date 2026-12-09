package com.agendagamer.api.web;

import java.util.List;
import java.util.Map;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import com.agendagamer.api.config.SessionStore.User;
import com.agendagamer.api.service.GameService;

/** Leitura das publicações recentes para o alerta visual da plataforma. */
@RestController
@RequestMapping("/notificacoes")
public class NotificationPageController {
  private final PageSessionService sessions;
  private final GameService games;

  public NotificationPageController(PageSessionService sessions, GameService games) {
    this.sessions = sessions;
    this.games = games;
  }

  @GetMapping(value = "/novas", produces = MediaType.APPLICATION_JSON_VALUE)
  public List<Map<String,Object>> recent(HttpSession session) {
    User user = sessions.requireRole(session, "Player");
    return games.news(user);
  }
}
