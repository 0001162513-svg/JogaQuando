package com.agendagamer.api.security;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;

class NicknameValidatorTest {
  @Test void acceptsNormalNickname() {
    assertTrue(NicknameValidator.isAllowed("ana_player"));
    assertTrue(NicknameValidator.isAllowed("gamer123"));
    assertTrue(NicknameValidator.isAllowed("123gamer"));
    assertFalse(NicknameValidator.isAllowed("ab"));
    assertFalse(NicknameValidator.isAllowed("nome com espaço"));
    assertFalse(NicknameValidator.isAllowed("<script>"));
    assertFalse(NicknameValidator.isAllowed(".nickname"));
    assertFalse(NicknameValidator.isAllowed("nickname."));
  }

  @Test void blocksBrazilianProfanityAndObfuscatedWords() {
    assertFalse(NicknameValidator.isAllowed("puta123"));
    assertFalse(NicknameValidator.isAllowed("Viado"));
    assertFalse(NicknameValidator.isAllowed("V1ad0"));
    assertFalse(NicknameValidator.isAllowed("v.i.a.d.o"));
    assertFalse(NicknameValidator.isAllowed("PlayerViado"));
    assertFalse(NicknameValidator.isAllowed("playerviado"));
    assertFalse(NicknameValidator.isAllowed("p0rr4"));
  }

  @Test void blocksReservedNamesEvenWhenCombinedWithSeparators() {
    assertFalse(NicknameValidator.isAllowed("moderador"));
    assertFalse(NicknameValidator.isAllowed("admin_jq"));
  }

  @Test void validatesFullNameAndRejectsOffensiveTerms() {
    assertTrue(NicknameValidator.isValidFullName("Ana Beatriz Lima"));
    assertTrue(NicknameValidator.isValidFullName("João da Silva"));
    assertTrue(NicknameValidator.isValidFullName("Maria D'Ávila"));
    assertTrue(NicknameValidator.isValidFullName("Ana-Maria da Silva"));
    assertTrue(NicknameValidator.isValidFullName("Joa\\u0303o da Silva"));
    assertTrue(NicknameValidator.isValidFullName("  João   da Silva  "));
    assertFalse(NicknameValidator.isValidFullName("Ana"));
    assertFalse(NicknameValidator.isValidFullName("Viado Silva"));
    assertFalse(NicknameValidator.isValidFullName("Maria Porra"));
    assertFalse(NicknameValidator.isValidFullName("João123 Silva"));
  }
}
