package com.agendagamer.api.service;

import java.time.LocalDate;
import java.time.Period;
import java.time.ZoneId;

/** Regras de idade do cadastro e faixa etária exibida nos perfis. */
public final class AgePolicy {
  public static final int MIN_AGE = 14;
  public static final int MAX_AGE = 80;
  private static final ZoneId ZONE = ZoneId.of("America/Sao_Paulo");

  private AgePolicy() {}

  public static LocalDate today() {
    return LocalDate.now(ZONE);
  }

  /** Data de nascimento mais antiga aceita, calculada a partir do dia atual. */
  public static LocalDate minimumBirthDate() {
    return today().minusYears(MAX_AGE);
  }

  /** Data de nascimento mais recente aceita, calculada a partir do dia atual. */
  public static LocalDate maximumBirthDate() {
    return today().minusYears(MIN_AGE);
  }

  public static int age(LocalDate birthDate) {
    return Period.between(birthDate, today()).getYears();
  }

  public static boolean isValidAge(int age) {
    return age >= MIN_AGE && age <= MAX_AGE;
  }

  /** Confere se uma pessoa pode visualizar um jogo pela classificação etária. */
  public static boolean canViewRating(String rating, int age) {
    if (!isValidAge(age) || rating == null) return false;
    return switch (rating) {
      case "14+", "Não" -> true;
      case "16+" -> age >= 16;
      case "18+", "Sim" -> age >= 18;
      default -> false;
    };
  }

  public static String ageBand(LocalDate birthDate) {
    if (birthDate == null) return "Não informada";
    return ageBand(age(birthDate));
  }

  public static String ageBand(int age) {
    if (age < MIN_AGE || age > MAX_AGE) return "Fora da faixa etária";
    if (age < 16) return "14+";
    if (age < 18) return "16+";
    return "18+";
  }
}
