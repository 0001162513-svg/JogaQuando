package com.agendagamer.api.security;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DocumentValidatorTest {
  @Test void acceptsValidCpfAndRejectsInvalidCpf() {
    assertTrue(DocumentValidator.isValidCpf("529.982.247-25"));
    assertFalse(DocumentValidator.isValidCpf("111.111.111-11"));
    assertFalse(DocumentValidator.isValidCpf("12345678901"));
    assertFalse(DocumentValidator.isValidCpf("abc52998224725"));
    assertFalse(DocumentValidator.isValidCpf("529.982.247.25"));
  }

  @Test void acceptsNumericAndAlphanumericCnpj() {
    assertTrue(DocumentValidator.isValidCnpj("12.345.678/0001-95"));
    assertTrue(DocumentValidator.isValidCnpj("12.ABC.345/01DE-35"));
    assertFalse(DocumentValidator.isValidCnpj("AAAAAAAAAAAA00"));
    assertFalse(DocumentValidator.isValidCnpj("12ABC34501DE99"));
    assertFalse(DocumentValidator.isValidCnpj("@@12ABC34501DE35"));
    assertFalse(DocumentValidator.isValidCnpj("12.ABC.345.01DE-35"));
  }
}
