package com.agendagamer.api.web;

import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Component;
import com.agendagamer.api.config.SessionStore;
import com.agendagamer.api.exception.ApiException;

/** Mantém a sessão das páginas Thymeleaf usando o mesmo SessionStore da API. */
@Component
public class PageSessionService {
  public static final String TOKEN_SESSION_KEY = "jogaquandoToken";
  private final SessionStore sessions;

  public PageSessionService(SessionStore sessions) {
    this.sessions = sessions;
  }

  public SessionStore.User current(HttpSession session) {
    if (session == null) return null;
    Object value = session.getAttribute(TOKEN_SESSION_KEY);
    return value instanceof String token ? sessions.find(token) : null;
  }

  public SessionStore.User require(HttpSession session) {
    SessionStore.User user = current(session);
    if (user == null) throw ApiException.unauthorized("Sua sessão expirou. Entre novamente.");
    return user;
  }

  public void refreshProfile(HttpSession session, String name, String email) {
    if (session == null) return;
    Object value = session.getAttribute(TOKEN_SESSION_KEY);
    if (!(value instanceof String token)) return;
    SessionStore.User current = sessions.find(token);
    if (current == null) return;
    sessions.update(token, new SessionStore.User(current.type(), current.id(), email,
        current.nickname(), name, current.birthDate()));
  }

  public SessionStore.User requireRole(HttpSession session, String role) {
    SessionStore.User user = require(session);
    if (!role.equals(user.type())) throw ApiException.forbidden("Você não tem permissão para acessar esta página.");
    return user;
  }

  public void logout(HttpSession session) {
    if (session == null) return;
    Object value = session.getAttribute(TOKEN_SESSION_KEY);
    if (value instanceof String token) sessions.remove(token);
    session.invalidate();
  }
}
