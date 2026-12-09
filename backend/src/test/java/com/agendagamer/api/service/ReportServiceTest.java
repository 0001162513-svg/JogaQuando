package com.agendagamer.api.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import com.agendagamer.api.config.SessionStore.User;
import com.agendagamer.api.dto.GameDtos.ModerationRequest;
import com.agendagamer.api.exception.ApiException;
import com.agendagamer.api.repository.ReportRepository;
import com.agendagamer.api.repository.UserRepository;

class ReportServiceTest {
  private ReportRepository reports;
  private UserRepository users;
  private GameService games;
  private ModerationService moderation;
  private ReportService service;

  @BeforeEach void setUp() {
    reports = mock(ReportRepository.class);
    users = mock(UserRepository.class);
    games = mock(GameService.class);
    moderation = mock(ModerationService.class);
    service = new ReportService(reports, users, games, moderation);
    when(users.isEmailVerified("Player", 7)).thenReturn(true);
    when(reports.targetExistsActive("idPlayerDenunciado", 12)).thenReturn(true);
    when(reports.isOwnedByReporter("idPlayerDenunciado", 12, "idPlayer", 7)).thenReturn(false);
    when(reports.countPending("idPlayer", 7)).thenReturn(0);
    when(reports.alreadyReported("idPlayer", 7, "idPlayerDenunciado", 12)).thenReturn(false);
  }

  @Test void playerCanReportAUserAndTheReporterIsTakenFromTheSession() {
    service.create(player(7), "PLAYER", 12, "Comportamento inadequado");

    verify(reports).lockReporter("idPlayer", 7);
    verify(reports).insert(eq("idPlayer"), eq(7), eq("idPlayerDenunciado"), eq(12),
        eq("Comportamento inadequado"), any(LocalDate.class));
  }

  @Test void fourthPendingReportIsBlocked() {
    when(reports.countPending("idPlayer", 7)).thenReturn(3);

    ApiException error = assertThrows(ApiException.class,
        () -> service.create(player(7), "PLAYER", 12, "Comportamento inadequado"));

    assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
    verify(reports, never()).insert(any(), org.mockito.ArgumentMatchers.anyInt(), any(),
        org.mockito.ArgumentMatchers.anyInt(), any(), any());
  }

  @Test void sameReporterCannotReportTheSameTargetTwiceEvenAfterThePreviousDecision() {
    when(reports.alreadyReported("idPlayer", 7, "idPlayerDenunciado", 12)).thenReturn(true);

    ApiException error = assertThrows(ApiException.class,
        () -> service.create(player(7), "PLAYER", 12, "Outro motivo"));

    assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
    verify(reports, never()).insert(any(), org.mockito.ArgumentMatchers.anyInt(), any(),
        org.mockito.ArgumentMatchers.anyInt(), any(), any());
  }


  @Test void responsibleCanReportAPlayerUsingTheResponsibleForeignKeyAsReporter() {
    when(users.isEmailVerified("ResponsavelJogo", 11)).thenReturn(true);
    when(reports.targetExistsActive("idPlayerDenunciado", 12)).thenReturn(true);
    when(reports.isOwnedByReporter("idPlayerDenunciado", 12, "idResponsavelJogo", 11)).thenReturn(false);
    when(reports.countPending("idResponsavelJogo", 11)).thenReturn(0);
    when(reports.alreadyReported("idResponsavelJogo", 11, "idPlayerDenunciado", 12)).thenReturn(false);

    service.create(responsible(11), "PLAYER", 12, "Comportamento inadequado");

    verify(reports).lockReporter("idResponsavelJogo", 11);
    verify(reports).insert(eq("idResponsavelJogo"), eq(11), eq("idPlayerDenunciado"), eq(12),
        eq("Comportamento inadequado"), any(LocalDate.class));
  }

  @Test void reporterCannotReportTheirOwnProfileOrContent() {
    when(reports.targetExistsActive("idPlayerDenunciado", 7)).thenReturn(true);
    when(reports.isOwnedByReporter("idPlayerDenunciado", 7, "idPlayer", 7)).thenReturn(true);

    ApiException error = assertThrows(ApiException.class,
        () -> service.create(player(7), "PLAYER", 7, "Meu próprio perfil"));

    assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
    verify(reports, never()).lockReporter(any(), org.mockito.ArgumentMatchers.anyInt());
    verify(reports, never()).insert(any(), org.mockito.ArgumentMatchers.anyInt(), any(),
        org.mockito.ArgumentMatchers.anyInt(), any(), any());
  }

  @Test void unverifiedReporterCannotSendReports() {
    when(users.isEmailVerified("Player", 7)).thenReturn(false);

    ApiException error = assertThrows(ApiException.class,
        () -> service.create(player(7), "PLAYER", 12, "Comportamento inadequado"));

    assertEquals(HttpStatus.FORBIDDEN, error.getStatusCode());
    verify(reports, never()).lockReporter(any(), org.mockito.ArgumentMatchers.anyInt());
  }

  @Test void approvalOfACommentDeactivatesTheCommentThroughExistingModeration() {
    Map<String,Object> row = new HashMap<>();
    row.put("estado", "pendente");
    row.put("idComentario", 33);
    row.put("descricao", "Comentário ofensivo");
    when(reports.findForUpdate(91)).thenReturn(row);
    when(reports.updateDecision(91, 4, "Aprovada")).thenReturn(1);

    service.decide(admin(4), 91, "Aprovada");

    verify(moderation).update(eq(admin(4)), eq("comentarios"), eq(33),
        any(ModerationRequest.class));
    verify(reports).updateDecision(91, 4, "Aprovada");
  }

  @Test void rejectionDoesNotModerateTheTarget() {
    Map<String,Object> row = new HashMap<>();
    row.put("estado", "pendente");
    row.put("idComentario", 33);
    row.put("descricao", "Denúncia sem fundamento");
    when(reports.findForUpdate(92)).thenReturn(row);
    when(reports.updateDecision(92, 4, "Recusada")).thenReturn(1);

    service.decide(admin(4), 92, "Recusada");

    verify(moderation, never()).update(any(), any(), org.mockito.ArgumentMatchers.anyInt(), any());
    verify(reports).updateDecision(92, 4, "Recusada");
  }

  private static User player(int id) {
    return new User("Player", id, "player@example.com", "player", "Player", LocalDate.of(2000, 1, 1));
  }


  private static User responsible(int id) {
    return new User("ResponsavelJogo", id, "dev@example.com", "dev", "Dev", LocalDate.of(1990, 1, 1));
  }

  private static User admin(int id) {
    return new User("Administrador", id, "admin@example.com", "admin", "Admin", LocalDate.of(1980, 1, 1));
  }
}
