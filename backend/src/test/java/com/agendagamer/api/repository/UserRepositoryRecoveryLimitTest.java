package com.agendagamer.api.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class UserRepositoryRecoveryLimitTest {
  @Test void startsTheFirstEightHourWindowAtOneRequest() {
    UserRepository.RecoveryWindow next =
        UserRepository.nextRecoveryWindow(null, null, 1_800_000_000L);

    assertTrue(next.allowed());
    assertEquals(1_800_000_000L, next.startedAt());
    assertEquals(1, next.requests());
  }

  @Test void allowsTheSecondAndThirdRequestsInTheSameWindow() {
    UserRepository.RecoveryWindow second =
        UserRepository.nextRecoveryWindow("recuperacao_senha", "old-token|1800000000|1",
            1_800_000_100L);
    UserRepository.RecoveryWindow third =
        UserRepository.nextRecoveryWindow("recuperacao_senha", "new-token|1800000000|2",
            1_800_000_200L);

    assertTrue(second.allowed());
    assertEquals(2, second.requests());
    assertEquals(1_800_000_000L, second.startedAt());
    assertTrue(third.allowed());
    assertEquals(3, third.requests());
    assertEquals(1_800_000_000L, third.startedAt());
  }

  @Test void blocksTheFourthRequestBeforeEightHoursHavePassed() {
    UserRepository.RecoveryWindow fourth =
        UserRepository.nextRecoveryWindow("recuperacao_senha", "third-token|1800000000|3",
            1_800_000_300L);

    assertFalse(fourth.allowed());
    assertEquals(3, fourth.requests());
    assertEquals(1_800_000_000L, fourth.startedAt());
  }

  @Test void startsANewWindowAfterEightHours() {
    long start = 1_800_000_000L;
    UserRepository.RecoveryWindow next =
        UserRepository.nextRecoveryWindow("recuperacao_senha", "third-token|" + start + "|3",
            start + 8 * 60 * 60L);

    assertTrue(next.allowed());
    assertEquals(start + 8 * 60 * 60L, next.startedAt());
    assertEquals(1, next.requests());
  }

  @Test void keepsTheRateLimitAfterThePreviousTokenWasConsumed() {
    UserRepository.RecoveryWindow next =
        UserRepository.nextRecoveryWindow("recuperacao_senha", "|1800000000|3",
            1_800_000_300L);

    assertFalse(next.allowed());
    assertEquals(3, next.requests());
  }

  @Test void doesNotCarryRecoveryAttemptsFromOtherTokenTypes() {
    UserRepository.RecoveryWindow next =
        UserRepository.nextRecoveryWindow("verificacao", "verification-token|1800000000|3",
            1_800_000_300L);

    assertTrue(next.allowed());
    assertEquals(1, next.requests());
  }

  @Test void safelyStartsANewWindowForLegacyOrMalformedTokens() {
    UserRepository.RecoveryWindow legacy =
        UserRepository.nextRecoveryWindow("recuperacao_senha", "old-uuid-token", 1_800_000_000L);
    UserRepository.RecoveryWindow malformed =
        UserRepository.nextRecoveryWindow("recuperacao_senha", "uuid|not-a-time|9", 1_800_000_100L);

    assertTrue(legacy.allowed());
    assertEquals(1, legacy.requests());
    assertTrue(malformed.allowed());
    assertEquals(1, malformed.requests());
  }
}
