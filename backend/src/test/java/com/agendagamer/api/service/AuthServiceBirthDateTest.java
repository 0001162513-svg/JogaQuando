package com.agendagamer.api.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import com.agendagamer.api.exception.ApiException;

class AuthServiceBirthDateTest {
  @Test void acceptsExactlyFourteenYearsOld() {
    LocalDate birthDate = AgePolicy.maximumBirthDate();
    assertEquals(birthDate, AuthService.parseBirthDate(birthDate.toString()));
  }

  @Test void acceptsExactlyEightyYearsOld() {
    LocalDate birthDate = AgePolicy.minimumBirthDate();
    assertEquals(birthDate, AuthService.parseBirthDate(birthDate.toString()));
  }

  @Test void rejectsPeopleYoungerThanFourteen() {
    LocalDate birthDate = AgePolicy.maximumBirthDate().plusDays(1);
    assertThrows(ApiException.class, () -> AuthService.parseBirthDate(birthDate.toString()));
  }

  @Test void rejectsPeopleOlderThanEighty() {
    LocalDate birthDate = AgePolicy.minimumBirthDate().minusDays(1);
    assertThrows(ApiException.class, () -> AuthService.parseBirthDate(birthDate.toString()));
  }

  @Test void rejectsFutureBirthDate() {
    assertThrows(ApiException.class, () -> AuthService.parseBirthDate(AgePolicy.today().plusDays(1).toString()));
  }
}
