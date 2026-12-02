package com.agendagamer.api.service;

import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import com.agendagamer.api.config.SessionStore.User;
import com.agendagamer.api.dto.GameDtos.ModerationRequest;
import com.agendagamer.api.exception.ApiException;
import com.agendagamer.api.repository.ModerationRepository;

@Service
public class ModerationService {
  private final ModerationRepository repository;
  public ModerationService(ModerationRepository repository) { this.repository = repository; }

  public List<Map<String,Object>> list(User user, String type) { admin(user); return repository.list(table(type)); }
  public List<Map<String,Object>> history(User user) { admin(user); return repository.history(); }

  public void update(User user, String type, int id, ModerationRequest request) {
    admin(user);
    if (request == null || !"desativo".equals(request.estado())) {
      throw ApiException.badRequest("A moderação permite somente banir ou remover registros; não há reversão.");
    }
    if (request.justificativa() == null || request.justificativa().isBlank()) {
      throw ApiException.badRequest("Informe a justificativa do banimento ou da remoção");
    }
    String table = table(type);
    boolean found = repository.update(table, primaryKey(table), id, request.estado(), request.justificativa());
    if (!found) throw ApiException.badRequest("Registro não encontrado");
  }

  private static void admin(User u) {
    if (u == null || !u.type().equals("Administrador")) throw ApiException.forbidden("Ação exclusiva de Administrador");
  }
  private static String table(String type) {
    return switch (type) {
      case "players" -> "Player";
      case "responsaveis" -> "ResponsavelJogo";
      case "jogos" -> "Jogo";
      case "publicacoes" -> "Publicacao";
      case "comentarios" -> "Comentario";
      default -> throw ApiException.badRequest("Tipo de moderação inválido");
    };
  }
  private static String primaryKey(String table) {
    return switch (table) {
      case "Player" -> "idPlayer";
      case "ResponsavelJogo" -> "idResponsavelJogo";
      case "Jogo" -> "idJogo";
      case "Publicacao" -> "idpublicacao";
      default -> "idComentario";
    };
  }
}
