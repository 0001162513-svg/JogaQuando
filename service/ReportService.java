package com.agendagamer.api.service;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.agendagamer.api.config.SessionStore.User;
import com.agendagamer.api.dto.GameDtos.ModerationRequest;
import com.agendagamer.api.exception.ApiException;
import com.agendagamer.api.repository.ReportRepository;
import com.agendagamer.api.repository.UserRepository;

/** Regras para criar, consultar e analisar denúncias, sem armazenar cópias permanentes dos alvos. */
@Service
public class ReportService {
  public static final int MAX_PENDING_REPORTS = 3;

  private final ReportRepository reports;
  private final UserRepository users;
  private final GameService games;
  private final ModerationService moderation;

  public ReportService(ReportRepository reports, UserRepository users,
                       GameService games, ModerationService moderation) {
    this.reports = reports;
    this.users = users;
    this.games = games;
    this.moderation = moderation;
  }

  /** O denunciante é sempre obtido da sessão. O formulário não pode escolher o próprio autor. */
  @Transactional
  public void create(User reporter, String targetType, int targetId, String description) {
    String reporterColumn = reporterColumn(reporter);
    if (!users.isEmailVerified(reporter.type(), reporter.id())) {
      throw ApiException.forbidden("Confirme seu e-mail em Meu perfil antes de enviar uma denúncia.");
    }
    if (description == null || description.isBlank() || description.trim().length() > 500) {
      throw ApiException.badRequest("Descreva o motivo da denúncia em até 500 caracteres.");
    }
    if (targetId <= 0) throw ApiException.badRequest("Conteúdo denunciado inválido.");

    String normalizedType = normalizeTargetType(targetType);
    String targetColumn = targetColumn(normalizedType);
    if (!reports.targetExistsActive(targetColumn, targetId)) {
      throw new ApiException(HttpStatus.NOT_FOUND, "O conteúdo que você tentou denunciar não está mais disponível.");
    }
    ensureTargetIsVisible(reporter, normalizedType, targetId);
    if (reports.isOwnedByReporter(targetColumn, targetId, reporterColumn, reporter.id())) {
      throw ApiException.badRequest("Você não pode denunciar seu próprio conteúdo ou perfil.");
    }

    // Bloqueia concorrência entre duas requisições do mesmo usuário antes de contar e inserir.
    reports.lockReporter(reporterColumn, reporter.id());
    if (reports.alreadyReported(reporterColumn, reporter.id(), targetColumn, targetId)) {
      throw ApiException.conflict("Você já denunciou este conteúdo. Não é possível enviar outra denúncia para o mesmo alvo.");
    }
    if (reports.countPending(reporterColumn, reporter.id()) >= MAX_PENDING_REPORTS) {
      throw ApiException.conflict("Você já possui três denúncias aguardando análise. Aguarde a análise de alguma delas para enviar outra.");
    }

    reports.insert(reporterColumn, reporter.id(), targetColumn, targetId,
        description.trim(), LocalDate.now(ZoneId.of("America/Sao_Paulo")));
  }

  public List<Map<String,Object>> listForAdmin(User user) {
    requireAdministrator(user);
    return reports.listForAdmin();
  }

  @Transactional
  public void decide(User administrator, int reportId, String decision) {
    requireAdministrator(administrator);
    if (!"Aprovada".equals(decision) && !"Recusada".equals(decision)) {
      throw ApiException.badRequest("Escolha aprovar ou recusar a denúncia.");
    }

    Map<String,Object> report = reports.findForUpdate(reportId);
    if (report == null) throw new ApiException(HttpStatus.NOT_FOUND, "Denúncia não encontrada.");
    if (!"pendente".equals(String.valueOf(report.get("estado")))) {
      throw ApiException.conflict("Esta denúncia já foi analisada.");
    }

    if ("Aprovada".equals(decision)) {
      Target target = findTarget(report);
      String reason = ("Denúncia #" + reportId + " aprovada: " + value(report.get("descricao")));
      if (reason.length() > 500) reason = reason.substring(0, 500);
      moderation.update(administrator, target.moderationCategory(), target.id(),
          new ModerationRequest("desativo", reason));
    }

    if (reports.updateDecision(reportId, administrator.id(), decision) == 0) {
      throw ApiException.conflict("A denúncia foi alterada por outra operação. Atualize a página e tente novamente.");
    }
  }

  private void ensureTargetIsVisible(User reporter, String targetType, int targetId) {
    switch (targetType) {
      case "JOGO" -> games.one(targetId, reporter);
      case "PUBLICACAO" -> games.comments(targetId, reporter);
      case "COMENTARIO" -> {
        Integer gameId = reports.gameIdForComment(targetId);
        if (gameId == null) throw new ApiException(HttpStatus.NOT_FOUND, "Comentário não encontrado.");
        games.one(gameId, reporter);
      }
      case "PLAYER", "RESPONSAVEL" -> { /* Perfis públicos não dependem da faixa etária do jogo. */ }
      default -> throw ApiException.badRequest("Tipo de conteúdo inválido.");
    }
  }

  private static String reporterColumn(User reporter) {
    if (reporter == null) throw ApiException.unauthorized("Entre na plataforma para denunciar.");
    return switch (reporter.type()) {
      case "Player" -> "idPlayer";
      case "ResponsavelJogo" -> "idResponsavelJogo";
      default -> throw ApiException.forbidden("Somente Players e Responsáveis podem enviar denúncias.");
    };
  }

  private static String normalizeTargetType(String value) {
    if (value == null) throw ApiException.badRequest("Selecione o conteúdo que deseja denunciar.");
    return switch (value.trim().toUpperCase(java.util.Locale.ROOT)) {
      case "PLAYER" -> "PLAYER";
      case "RESPONSAVEL", "RESPONSAVELJOGO", "DESENVOLVEDOR" -> "RESPONSAVEL";
      case "JOGO" -> "JOGO";
      case "PUBLICACAO" -> "PUBLICACAO";
      case "COMENTARIO" -> "COMENTARIO";
      default -> throw ApiException.badRequest("Tipo de conteúdo inválido.");
    };
  }

  private static String targetColumn(String targetType) {
    return switch (targetType) {
      case "PLAYER" -> "idPlayerDenunciado";
      case "RESPONSAVEL" -> "idResponsavelDenunciado";
      case "JOGO" -> "idJogo";
      case "PUBLICACAO" -> "idPublicacao";
      case "COMENTARIO" -> "idComentario";
      default -> throw ApiException.badRequest("Tipo de conteúdo inválido.");
    };
  }

  private static Target findTarget(Map<String,Object> report) {
    if (report.get("idPlayerDenunciado") != null) return new Target("players", number(report.get("idPlayerDenunciado")));
    if (report.get("idResponsavelDenunciado") != null) return new Target("responsaveis", number(report.get("idResponsavelDenunciado")));
    if (report.get("idJogo") != null) return new Target("jogos", number(report.get("idJogo")));
    if (report.get("idPublicacao") != null) return new Target("publicacoes", number(report.get("idPublicacao")));
    if (report.get("idComentario") != null) return new Target("comentarios", number(report.get("idComentario")));
    throw ApiException.conflict("O conteúdo denunciado não está mais disponível para análise.");
  }

  private static void requireAdministrator(User user) {
    if (user == null) throw ApiException.unauthorized("Entre com uma conta de Administrador.");
    if (!"Administrador".equals(user.type())) throw ApiException.forbidden("Ação exclusiva de Administrador.");
  }

  private static int number(Object value) {
    return value instanceof Number number ? number.intValue() : Integer.parseInt(String.valueOf(value));
  }

  private static String value(Object value) { return value == null ? "" : value.toString(); }

  private record Target(String moderationCategory, int id) { }
}
