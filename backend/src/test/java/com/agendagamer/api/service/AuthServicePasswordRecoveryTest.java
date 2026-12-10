package com.agendagamer.api.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jasypt.encryption.pbe.StandardPBEStringEncryptor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.http.HttpStatus;
import com.agendagamer.api.config.SessionStore;
import com.agendagamer.api.dto.AuthDtos;
import com.agendagamer.api.exception.ApiException;
import com.agendagamer.api.repository.UserRepository;
import com.agendagamer.api.security.PasswordCryptoService;
import com.agendagamer.api.security.PersonalDataCryptoService;

class AuthServicePasswordRecoveryTest {
  private UserRepository users;
  private PasswordCryptoService passwords;
  private EmailJsService emailJs;
  private PersonalDataCryptoService personalData;
  private AuthService auth;
  private List<Map<String,Object>> players;
  private List<Map<String,Object>> responsibles;

  @BeforeEach void setUp() {
    users = Mockito.mock(UserRepository.class);
    passwords = Mockito.mock(PasswordCryptoService.class);
    emailJs = Mockito.mock(EmailJsService.class);
    when(passwords.encrypt(anyString())).thenReturn("encrypted-new-password");
    when(emailJs.recoveryConfigurationProblems()).thenReturn(List.of());
    when(emailJs.sendRecoveryKeyEmailWithDiagnostics(
        anyString(), anyString(), anyString(), anyString())).thenReturn(
            new EmailJsService.DeliveryResult(EmailJsService.DeliveryStatus.ACCEPTED, 200, null));

    StandardPBEStringEncryptor encryptor = new StandardPBEStringEncryptor();
    encryptor.setPassword("test-only-personal-data-key");
    encryptor.initialize();
    personalData = new PersonalDataCryptoService(encryptor);

    players = new ArrayList<>();
    responsibles = new ArrayList<>();
    when(users.findAll("Player")).thenAnswer(call -> players);
    when(users.findAll("ResponsavelJogo")).thenAnswer(call -> responsibles);
    when(users.findAll("Administrador")).thenReturn(List.of());
    auth = new AuthService(users, passwords, personalData, new SessionStore(), emailJs);
  }

  @Test void sendsEmailResetTokenThroughTheExistingRecoveryEmailTemplate() {
    players.add(user("idPlayer", 17, "player@example.com", true));
    when(users.issuePasswordRecoveryToken(eq("Player"), eq("idPlayer"), eq(17), anyString())).thenReturn(1);

    assertTrue(auth.requestPasswordResetByEmail("PLAYER@example.com"));

    ArgumentCaptor<String> token = ArgumentCaptor.forClass(String.class);
    verify(users).issuePasswordRecoveryToken(eq("Player"), eq("idPlayer"), eq(17), token.capture());
    verify(emailJs).sendRecoveryKeyEmailWithDiagnostics(
        eq("player@example.com"), eq("Ana Beatriz Lima"), eq(token.getValue()), anyString());
    assertEquals(token.getValue(), UUID.fromString(token.getValue()).toString());
  }

  @Test void doesNotSendResetEmailToAnUnverifiedAccount() {
    players.add(user("idPlayer", 18, "pending@example.com", false));

    assertFalse(auth.requestPasswordResetByEmail("pending@example.com"));

    verify(users, never()).issuePasswordRecoveryToken(anyString(), anyString(), org.mockito.ArgumentMatchers.anyInt(), anyString());
    verify(emailJs, never()).sendRecoveryKeyEmailWithDiagnostics(
        anyString(), anyString(), anyString(), anyString());
  }

  @Test void doesNotOfferEmailRecoveryForAdministratorAccounts() {
    Map<String,Object> admin = user("idAdministrador", 3, "admin@example.com", true);
    when(users.findAll("Administrador")).thenReturn(List.of(admin));

    assertFalse(auth.requestPasswordResetByEmail("admin@example.com"));

    verify(users, never()).findAll("Administrador");
    verify(emailJs, never()).sendRecoveryKeyEmailWithDiagnostics(
        anyString(), anyString(), anyString(), anyString());
  }

  @Test void countsTheAttemptEvenWhenTheExistingEmailTemplateCannotSend() {
    players.add(user("idPlayer", 19, "player@example.com", true));
    when(users.issuePasswordRecoveryToken(eq("Player"), eq("idPlayer"), eq(19), anyString())).thenReturn(1);
    when(emailJs.sendRecoveryKeyEmailWithDiagnostics(
        anyString(), anyString(), anyString(), anyString())).thenReturn(
            new EmailJsService.DeliveryResult(EmailJsService.DeliveryStatus.REJECTED, 400, null));

    assertFalse(auth.requestPasswordResetByEmail("player@example.com"));

    ArgumentCaptor<String> token = ArgumentCaptor.forClass(String.class);
    verify(users).issuePasswordRecoveryToken(eq("Player"), eq("idPlayer"), eq(19), token.capture());
    verify(users).clearPasswordRecoveryTokenPreservingLimit(
        eq("Player"), eq("idPlayer"), eq(19), eq(token.getValue()));
  }

  @Test void reportsMissingEmailJsConfigurationWithoutConsumingAnAttempt() {
    players.add(user("idPlayer", 24, "player@example.com", true));
    when(emailJs.recoveryConfigurationProblems()).thenReturn(List.of("EMAILJS_ENABLED"));

    AuthService.RecoveryEmailRequestResult result =
        auth.requestPasswordResetByEmailWithDiagnostics("player@example.com", "TEST1234");

    assertEquals(AuthService.RecoveryEmailStatus.EMAIL_NOT_CONFIGURED, result.status());
    assertEquals("EMAILJS_ENABLED", result.details());
    verify(users, never()).issuePasswordRecoveryToken(
        anyString(), anyString(), org.mockito.ArgumentMatchers.anyInt(), anyString());
    verify(emailJs, never()).sendRecoveryKeyEmailWithDiagnostics(
        anyString(), anyString(), anyString(), anyString());
  }

  @Test void reportsTheEmailJsHttpFailureWithItsDiagnosticStatus() {
    players.add(user("idPlayer", 25, "player@example.com", true));
    when(users.issuePasswordRecoveryToken(eq("Player"), eq("idPlayer"), eq(25), anyString())).thenReturn(1);
    when(emailJs.sendRecoveryKeyEmailWithDiagnostics(
        anyString(), anyString(), anyString(), eq("ABC12345"))).thenReturn(
            new EmailJsService.DeliveryResult(EmailJsService.DeliveryStatus.REJECTED, 400, null));

    AuthService.RecoveryEmailRequestResult result =
        auth.requestPasswordResetByEmailWithDiagnostics("player@example.com", "ABC12345");

    assertEquals(AuthService.RecoveryEmailStatus.EMAIL_PROVIDER_REJECTED, result.status());
    assertEquals(400, result.providerHttpStatus());
    verify(users).clearPasswordRecoveryTokenPreservingLimit(
        eq("Player"), eq("idPlayer"), eq(25), anyString());
  }

  @Test void rejectsMalformedEmailBeforeSearchingForAnAccount() {
    assertThrows(ApiException.class,
        () -> auth.requestPasswordResetByEmailWithDiagnostics("endereco-invalido", "TEST1234"));
    verify(users, never()).findAll("Player");
  }

  @Test void blocksTheFourthRecoveryRequestWithinEightHours() {
    players.add(user("idPlayer", 23, "player@example.com", true));
    when(users.issuePasswordRecoveryToken(eq("Player"), eq("idPlayer"), eq(23), anyString())).thenReturn(-1);

    ApiException error = assertThrows(ApiException.class,
        () -> auth.requestPasswordResetByEmail("player@example.com"));

    assertEquals(HttpStatus.TOO_MANY_REQUESTS, error.getStatusCode());
    verify(emailJs, never()).sendRecoveryKeyEmailWithDiagnostics(
        anyString(), anyString(), anyString(), anyString());
  }

  @Test void resetsPasswordWithEmailTokenAndLeavesAdminOutsideTheFlow() {
    players.add(user("idPlayer", 20, "player@example.com", true));
    when(users.updatePasswordWithRecoveryToken(
        "Player", "idPlayer", 20, "reset-token", "encrypted-new-password")).thenReturn(1);

    auth.resetWithToken(new AuthDtos.PasswordResetWithToken(
        "player@example.com", " reset-token ", "NovaSenha@123", "NovaSenha@123"));

    verify(users).updatePasswordWithRecoveryToken(
        "Player", "idPlayer", 20, "reset-token", "encrypted-new-password");
  }

  @Test void rejectsExpiredOrAlreadyUsedEmailResetToken() {
    players.add(user("idPlayer", 21, "player@example.com", true));

    ApiException error = assertThrows(ApiException.class, () -> auth.resetWithToken(
        new AuthDtos.PasswordResetWithToken(
            "player@example.com", "expired-token", "NovaSenha@123", "NovaSenha@123")));

    assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
    verify(users).updatePasswordWithRecoveryToken(
        "Player", "idPlayer", 21, "expired-token", "encrypted-new-password");
  }

  @Test void keepsTheOriginalRecoveryKeyResetMethodWorking() {
    Map<String,Object> player = user("idPlayer", 22, "player@example.com", true);
    player.put("chaveRecuperacao", "recovery-key-36-characters");
    players.add(player);
    when(users.updatePassword(
        "Player", "idPlayer", 22, "recovery-key-36-characters", "encrypted-new-password")).thenReturn(1);

    auth.reset(new AuthDtos.PasswordReset(
        "player@example.com", "recovery-key-36-characters", "NovaSenha@123", "NovaSenha@123"));

    verify(users).updatePassword(
        "Player", "idPlayer", 22, "recovery-key-36-characters", "encrypted-new-password");
  }

  private Map<String,Object> user(String idColumn, int id, String email, boolean verified) {
    Map<String,Object> row = new HashMap<>();
    row.put(idColumn, id);
    row.put("email", personalData.encrypt(email));
    row.put("nome", "Ana Beatriz Lima");
    row.put("estado", "ativo");
    row.put("emailVerificado", verified);
    return row;
  }
}
