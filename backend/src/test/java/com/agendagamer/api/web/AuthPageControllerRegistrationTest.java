package com.agendagamer.api.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;
import com.agendagamer.api.dto.AuthDtos;
import com.agendagamer.api.repository.UserRepository;
import com.agendagamer.api.service.AuthService;
import com.agendagamer.api.service.EmailJsService;
import com.agendagamer.api.service.GameService;

class AuthPageControllerRegistrationTest {
  @Test
  void redirectsToLoginWithoutExposingCodeWhenEmailSendFails() {
    AuthService auth = mock(AuthService.class);
    when(auth.registerPlayer(any(AuthDtos.PlayerRegistration.class))).thenReturn(Map.of(
        "mensagem", "Cadastro realizado",
        "tokenVerificacao", "token-secreto-de-teste",
        "emailEnviado", "false"));
    AuthPageController controller = controller(auth);
    MockHttpSession session = new MockHttpSession();
    session.setAttribute("jogaquandoVerifyToken", "token-antigo");
    session.setAttribute("jogaQuandoVerificationEmailSent", true);
    RedirectAttributesModelMap redirect = new RedirectAttributesModelMap();

    String view = controller.register("player", "Ana Beatriz Lima", "ana_player",
        "52998224725", "2000-01-10", "ana@example.com", "Senha@123", "Senha@123",
        null, null, null, null, true, session, redirect);

    assertEquals("redirect:/login", view);
    assertNull(session.getAttribute("jogaquandoVerifyToken"));
    assertNull(session.getAttribute("jogaQuandoVerificationEmailSent"));
    assertTrue(redirect.getFlashAttributes().get("mensagem").toString().contains("Cadastro realizado"));
  }

  @Test
  void verificationPageNeverReceivesTheTokenEvenAfterSuccessfulSend() {
    AuthService auth = mock(AuthService.class);
    when(auth.registerPlayer(any(AuthDtos.PlayerRegistration.class))).thenReturn(Map.of(
        "mensagem", "Cadastro realizado",
        "tokenVerificacao", "token-secreto-de-teste",
        "emailEnviado", "true"));
    AuthPageController controller = controller(auth);
    MockHttpSession session = new MockHttpSession();
    RedirectAttributesModelMap redirect = new RedirectAttributesModelMap();

    assertEquals("redirect:/verificar-email", controller.register("player", "Ana Beatriz Lima",
        "ana_player", "52998224725", "2000-01-10", "ana@example.com", "Senha@123",
        "Senha@123", null, null, null, null, true, session, redirect));

    ExtendedModelMap model = new ExtendedModelMap();
    assertEquals("auth/verificar-email", controller.verification(session, model));
    assertTrue(Boolean.TRUE.equals(model.getAttribute("emailEnviado")));
    assertNull(model.getAttribute("token"));
    assertFalse(model.containsAttribute("tokenVerificacao"));
  }

  private static AuthPageController controller(AuthService auth) {
    return new AuthPageController(auth, mock(PageSessionService.class), mock(PageViewSupport.class),
        mock(UserRepository.class), mock(GameService.class), mock(EmailJsService.class));
  }
}
