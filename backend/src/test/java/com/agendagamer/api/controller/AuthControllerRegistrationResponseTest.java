package com.agendagamer.api.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.Map;
import org.junit.jupiter.api.Test;

class AuthControllerRegistrationResponseTest {
  @Test
  void neverReturnsVerificationTokenWhenEmailDeliveryFails() {
    Map<String,String> internalResult = Map.of(
        "mensagem", "Cadastro realizado",
        "emailEnviado", "false",
        "tokenVerificacao", "token-de-teste"
    );

    Map<String,String> publicResponse = AuthController.registrationResponse(internalResult);

    assertEquals("false", publicResponse.get("emailEnviado"));
    assertEquals("Cadastro realizado", publicResponse.get("mensagem"));
    assertFalse(publicResponse.containsKey("tokenVerificacao"));
  }

  @Test
  void neverReturnsVerificationTokenWhenEmailDeliverySucceeds() {
    Map<String,String> internalResult = Map.of(
        "mensagem", "Cadastro realizado",
        "emailEnviado", "true",
        "tokenVerificacao", "token-de-teste"
    );

    Map<String,String> publicResponse = AuthController.registrationResponse(internalResult);

    assertEquals("true", publicResponse.get("emailEnviado"));
    assertFalse(publicResponse.containsKey("tokenVerificacao"));
  }
}
