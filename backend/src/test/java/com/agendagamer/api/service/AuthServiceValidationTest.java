package com.agendagamer.api.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verify;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.jasypt.encryption.pbe.StandardPBEStringEncryptor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.http.HttpStatus;
import com.agendagamer.api.config.SessionStore;
import com.agendagamer.api.dto.AuthDtos;
import com.agendagamer.api.exception.ApiException;
import com.agendagamer.api.repository.UserRepository;
import com.agendagamer.api.security.PasswordCryptoService;
import com.agendagamer.api.security.PersonalDataCryptoService;

class AuthServiceValidationTest {
  private UserRepository users;
  private AuthService auth;
  private PasswordCryptoService passwords;
  private EmailJsService emailJs;
  private List<Map<String,Object>> players;
  private List<Map<String,Object>> responsibles;

  @BeforeEach void setUp() {
    users = Mockito.mock(UserRepository.class);
    passwords = Mockito.mock(PasswordCryptoService.class);
    when(passwords.encrypt(anyString())).thenReturn("password-cipher");
    emailJs = Mockito.mock(EmailJsService.class);
    StandardPBEStringEncryptor personalEncryptor = new StandardPBEStringEncryptor();
    personalEncryptor.setPassword("test-only-personal-data-key");
    personalEncryptor.initialize();
    PersonalDataCryptoService personalData = new PersonalDataCryptoService(personalEncryptor);
    players = new ArrayList<>();
    responsibles = new ArrayList<>();
    when(users.findAll("Player")).thenAnswer(call -> players);
    when(users.findAll("ResponsavelJogo")).thenAnswer(call -> responsibles);
    when(users.findAll("Administrador")).thenReturn(List.of());
    when(users.countNickname(anyString(), anyString())).thenReturn(0);
    auth = new AuthService(users, passwords, personalData, new SessionStore(), emailJs);
  }

  @Test void allowsLoginWhenEmailIsPendingSoTheUserCanBrowseThePlatform() {
    Map<String,Object> pending = new HashMap<>();
    pending.put("idPlayer", 17);
    pending.put("email", "pendente@email.com");
    pending.put("senha", "cipher");
    pending.put("nickName", "player_pendente");
    pending.put("nome", "Player Pendente");
    pending.put("dataNascimento", "2000-01-10");
    pending.put("estado", "ativo");
    pending.put("emailVerificado", false);
    players.add(pending);
    when(passwords.verify("Player@123", "cipher"))
        .thenReturn(new PasswordCryptoService.Verification(true, false));

    Map<String,Object> result = auth.login(new AuthDtos.LoginRequest("pendente@email.com", "Player@123"));

    assertEquals("Player", result.get("tipo"));
    assertEquals(17, ((SessionStore.User) result.get("usuario")).id());
  }

  @Test void sendsVerificationEmailAfterPlayerRegistration() {
    when(emailJs.sendVerificationEmail(eq("new.player@email.com"), eq("Ana Beatriz Lima"), anyString()))
        .thenReturn(true);

    Map<String,String> result = auth.registerPlayer(player("new.player@email.com", "52998224725"));

    assertEquals("true", result.get("emailEnviado"));
    assertEquals("Cadastro realizado", result.get("mensagem"));
    verify(emailJs).sendVerificationEmail(eq("new.player@email.com"), eq("Ana Beatriz Lima"), anyString());
  }

  @Test void blocksDuplicateEmailAcrossAccounts() {
    players.add(userRow("idPlayer", 1, "same@email.com", "11144477735"));
    AuthDtos.PlayerRegistration request = player("same@email.com", "52998224725");

    ApiException error = assertThrows(ApiException.class, () -> auth.registerPlayer(request));
    assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
  }

  @Test void blocksDuplicateCpfAcrossAccounts() {
    players.add(userRow("idPlayer", 1, "other@email.com", "52998224725"));
    AuthDtos.PlayerRegistration request = player("new@email.com", "529.982.247-25");

    ApiException error = assertThrows(ApiException.class, () -> auth.registerPlayer(request));
    assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
  }


  @Test void blocksDuplicateNicknameWithoutCaseSensitivity() {
    Map<String,Object> existing = userRow("idPlayer", 1, "old@email.com", "11144477735");
    existing.put("nickName", "Ana_Player");
    players.add(existing);
    AuthDtos.PlayerRegistration request = new AuthDtos.PlayerRegistration(
        "Ana Beatriz Lima", "ANA_PLAYER", "52998224725", "2000-01-10",
        "new@email.com", "Player@123", "Player@123");
    when(users.countNickname("Player", "ANA_PLAYER")).thenReturn(1);

    ApiException error = assertThrows(ApiException.class, () -> auth.registerPlayer(request));
    assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
  }

  @Test void blocksDuplicateAlphanumericCnpj() {
    responsibles.add(userRowWithCnpj(1, "old@email.com", "11144477735", "12ABC34501DE35"));
    AuthDtos.ResponsibleRegistration request = new AuthDtos.ResponsibleRegistration(
        "Marcos Oliveira", "novo_dev", "Pixel Forge", "93541134780",
        "12.ABC.345/01DE-35", "1990-08-22", "new@email.com", "contato@newstudio.com",
        "Responsavel@123", "Responsavel@123", false);

    ApiException error = assertThrows(ApiException.class, () -> auth.registerResponsible(request));
    assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
  }

  private static AuthDtos.PlayerRegistration player(String email, String cpf) {
    return new AuthDtos.PlayerRegistration("Ana Beatriz Lima", "ana_nova", cpf,
        "2000-01-10", email, "Player@123", "Player@123");
  }

  private static Map<String,Object> userRow(String idName, int id, String email, String cpf) {
    Map<String,Object> row = new HashMap<>();
    row.put(idName, id);
    row.put("email", email);
    row.put("cpf", cpf);
    row.put("emailEmpresarial", null);
    return row;
  }

  private static Map<String,Object> userRowWithCnpj(int id, String email, String cpf, String cnpj) {
    Map<String,Object> row = userRow("idResponsavelJogo", id, email, cpf);
    row.put("cnpj", cnpj);
    return row;
  }
}
