package com.agendagamer.api.security;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;

class EmailFormatValidatorTest {
  @Test
  void acceptsCommonEmailFormatsWithoutCheckingDomainExistence() {
    assertTrue(EmailFormatValidator.isValid("player@email.com"));
    assertTrue(EmailFormatValidator.isValid("first.last+tag@example.com"));
    assertTrue(EmailFormatValidator.isValid("name@studio.example.com"));
  }

  @Test
  void rejectsMalformedEmailFormats() {
    assertFalse(EmailFormatValidator.isValid(""));
    assertFalse(EmailFormatValidator.isValid("player"));
    assertFalse(EmailFormatValidator.isValid("player@"));
    assertFalse(EmailFormatValidator.isValid("@example.com"));
    assertFalse(EmailFormatValidator.isValid("player@@example.com"));
    assertFalse(EmailFormatValidator.isValid(".player@example.com"));
    assertFalse(EmailFormatValidator.isValid("player..name@example.com"));
    assertFalse(EmailFormatValidator.isValid("player@example"));
    assertFalse(EmailFormatValidator.isValid("player@-example.com"));
    assertFalse(EmailFormatValidator.isValid("player@example-.com"));
    assertFalse(EmailFormatValidator.isValid("player name@example.com"));
  }
}
