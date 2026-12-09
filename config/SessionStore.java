package com.agendagamer.api.config;

import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

@Component
public class SessionStore {
  public record User(String type, int id, String email, String nickname, String name, LocalDate birthDate) {}
  private final Map<String, User> sessions = new ConcurrentHashMap<>();
  public String create(User user) {
    String token = UUID.randomUUID().toString();
    sessions.put(token, user);
    return token;
  }
  public User find(String token) { return token == null ? null : sessions.get(token); }
  public void update(String token, User user) { if (token != null && user != null) sessions.replace(token, user); }
  public void remove(String token) { if (token != null) sessions.remove(token); }
  public void removeUser(String type, int id) {
    sessions.entrySet().removeIf(entry -> entry.getValue().type().equals(type) && entry.getValue().id() == id);
  }
}
