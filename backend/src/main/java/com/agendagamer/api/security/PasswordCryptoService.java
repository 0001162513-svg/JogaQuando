package com.agendagamer.api.security;

import org.jasypt.encryption.pbe.StandardPBEStringEncryptor;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

@Component
public class PasswordCryptoService {
  public record Verification(boolean valid, boolean needsUpgrade) {}

  private final StandardPBEStringEncryptor current;
  private final StandardPBEStringEncryptor legacy;

  public PasswordCryptoService(
      @Qualifier("passwordEncryptor") StandardPBEStringEncryptor current,
      @Qualifier("legacyPasswordEncryptor") StandardPBEStringEncryptor legacy) {
    this.current = current;
    this.legacy = legacy;
  }

  public String encrypt(String plainText) {
    return current.encrypt(plainText);
  }

  public Verification verify(String plainText, String cipherText) {
    try {
      if (plainText.equals(current.decrypt(cipherText))) {
        return new Verification(true, false);
      }
    } catch (RuntimeException ignored) {
      // Try the previous random-salt format below.
    }

    try {
      if (plainText.equals(legacy.decrypt(cipherText))) {
        return new Verification(true, true);
      }
    } catch (RuntimeException ignored) {
      // Invalid ciphertext or a password mismatch.
    }
    return new Verification(false, false);
  }
}
