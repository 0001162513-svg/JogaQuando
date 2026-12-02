package com.agendagamer.api.security;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class PasswordValidatorTest {
  @Test void acceptsPasswordMeetingRn09() {
    assertTrue(PasswordValidator.isValid("Player@123"));
  }

  @Test void rejectsPasswordWithoutRequiredParts() {
    assertFalse(PasswordValidator.isValid("player@123"));
    assertFalse(PasswordValidator.isValid("Player123"));
    assertFalse(PasswordValidator.isValid("Ab@123"));
    assertFalse(PasswordValidator.isValid(null));
  }

  @Test void requiresMatchingConfirmation() {
    assertTrue(PasswordValidator.confirmationMatches("Player@123", "Player@123"));
    assertFalse(PasswordValidator.confirmationMatches("Player@123", "Player@124"));
    assertFalse(PasswordValidator.confirmationMatches("Player@123", null));
  }
}
