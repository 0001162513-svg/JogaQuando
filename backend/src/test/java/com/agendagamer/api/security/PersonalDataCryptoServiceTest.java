package com.agendagamer.api.security;

import org.jasypt.encryption.pbe.StandardPBEStringEncryptor;
import org.jasypt.salt.StringFixedSaltGenerator;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PersonalDataCryptoServiceTest {
  private PersonalDataCryptoService service() {
    StandardPBEStringEncryptor encryptor = new StandardPBEStringEncryptor();
    encryptor.setAlgorithm("PBEWithMD5AndDES");
    encryptor.setPassword("test-key");
    encryptor.setSaltGenerator(new StringFixedSaltGenerator("JQ26Salt"));
    return new PersonalDataCryptoService(encryptor);
  }

  @Test
  void encryptsAndDecryptsPersonalDataWithJasypt() {
    PersonalDataCryptoService service = service();
    String cpf = "12345678901";
    String encrypted = service.encrypt(cpf);

    assertTrue(encrypted.startsWith("JQENC1:"));
    assertNotEquals(cpf, encrypted);
    assertEquals(cpf, service.decrypt(encrypted));
  }

  @Test
  void keepsLegacyPlainTextReadableUntilStartupMigrationEncryptsIt() {
    PersonalDataCryptoService service = service();
    assertEquals("person@example.com", service.decrypt("person@example.com"));
  }
}
