package com.agendagamer.api.security;

import java.util.Locale;
import org.jasypt.encryption.pbe.StandardPBEStringEncryptor;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

/** Criptografa e descriptografa dados pessoais exclusivamente com Jasypt. */
@Component
public class PersonalDataCryptoService {
  private static final String PREFIX = "JQENC1:";
  private final StandardPBEStringEncryptor encryptor;

  public PersonalDataCryptoService(
      @Qualifier("personalDataEncryptor") StandardPBEStringEncryptor encryptor) {
    this.encryptor = encryptor;
  }

  public String encrypt(String value) {
    if (value == null || value.isBlank()) return value;
    if (value.startsWith(PREFIX)) return value;
    return PREFIX + encryptor.encrypt(value);
  }

  public String decrypt(String value) {
    if (value == null || value.isBlank()) return value;
    if (!value.startsWith(PREFIX)) return value; // Permite migrar valores antigos em texto puro.
    return encryptor.decrypt(value.substring(PREFIX.length()));
  }

  public static String normalizeEmail(String email) {
    return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
  }

  public static String normalizeCpf(String cpf) {
    return cpf == null ? "" : cpf.replaceAll("\\D", "");
  }
}
