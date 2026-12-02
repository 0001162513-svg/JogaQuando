package com.agendagamer.api.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import org.junit.jupiter.api.Test;

class AgePolicyTest {
  @Test void groupsFourteenAndFifteenAsFourteenPlus() {
    assertEquals("14+", AgePolicy.ageBand(14));
    assertEquals("14+", AgePolicy.ageBand(15));
  }

  @Test void groupsSixteenAndSeventeenAsSixteenPlus() {
    assertEquals("16+", AgePolicy.ageBand(16));
    assertEquals("16+", AgePolicy.ageBand(17));
  }

  @Test void groupsAdultsAsEighteenPlus() {
    assertEquals("18+", AgePolicy.ageBand(18));
    assertEquals("18+", AgePolicy.ageBand(80));
  }

  @Test void rejectsAgesOutsideTheRegistrationRange() {
    assertEquals("Fora da faixa etária", AgePolicy.ageBand(13));
    assertEquals("Fora da faixa etária", AgePolicy.ageBand(81));
    org.junit.jupiter.api.Assertions.assertFalse(AgePolicy.isValidAge(13));
    org.junit.jupiter.api.Assertions.assertTrue(AgePolicy.isValidAge(14));
    org.junit.jupiter.api.Assertions.assertTrue(AgePolicy.isValidAge(80));
    org.junit.jupiter.api.Assertions.assertFalse(AgePolicy.isValidAge(81));
  }

  @Test void enforcesGameAgeRatingsOnTheServerPolicy() {
    org.junit.jupiter.api.Assertions.assertTrue(AgePolicy.canViewRating("14+", 14));
    org.junit.jupiter.api.Assertions.assertFalse(AgePolicy.canViewRating("16+", 14));
    org.junit.jupiter.api.Assertions.assertFalse(AgePolicy.canViewRating("18+", 16));
    org.junit.jupiter.api.Assertions.assertTrue(AgePolicy.canViewRating("16+", 16));
    org.junit.jupiter.api.Assertions.assertTrue(AgePolicy.canViewRating("18+", 18));
    org.junit.jupiter.api.Assertions.assertFalse(AgePolicy.canViewRating("18+", 81));
    org.junit.jupiter.api.Assertions.assertFalse(AgePolicy.canViewRating("classificacao-desconhecida", 20));
  }
}
