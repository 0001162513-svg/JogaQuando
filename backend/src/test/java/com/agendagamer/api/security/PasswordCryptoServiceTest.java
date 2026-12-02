package com.agendagamer.api.security;

import org.jasypt.encryption.pbe.StandardPBEStringEncryptor;
import org.jasypt.salt.StringFixedSaltGenerator;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PasswordCryptoServiceTest {
  @Test void encryptsAndDecryptsUsingFixedSalt() {
    StandardPBEStringEncryptor current = new StandardPBEStringEncryptor();
    current.setAlgorithm("PBEWithMD5AndDES");
    current.setPassword("test-key");
    current.setSaltGenerator(new StringFixedSaltGenerator("JQ26Salt"));

    StandardPBEStringEncryptor legacy = new StandardPBEStringEncryptor();
    legacy.setAlgorithm("PBEWithMD5AndDES");
    legacy.setPassword("test-key");

    PasswordCryptoService crypto = new PasswordCryptoService(current, legacy);
    String encrypted = crypto.encrypt("Senha@123");
    assertNotEquals("Senha@123", encrypted);
    assertTrue(crypto.verify("Senha@123", encrypted).valid());
    assertFalse(crypto.verify("SenhaErrada@123", encrypted).valid());
  }

  @Test void acceptsLegacyRandomSaltCiphertextsForMigration() {
    StandardPBEStringEncryptor current = new StandardPBEStringEncryptor();
    current.setAlgorithm("PBEWithMD5AndDES");
    current.setPassword("test-key");
    current.setSaltGenerator(new StringFixedSaltGenerator("JQ26Salt"));

    StandardPBEStringEncryptor legacy = new StandardPBEStringEncryptor();
    legacy.setAlgorithm("PBEWithMD5AndDES");
    legacy.setPassword("test-key");

    PasswordCryptoService crypto = new PasswordCryptoService(current, legacy);
    String oldCiphertext = legacy.encrypt("Senha@123");
    var verification = crypto.verify("Senha@123", oldCiphertext);
    assertTrue(verification.valid());
    assertTrue(verification.needsUpgrade());
  }
}
