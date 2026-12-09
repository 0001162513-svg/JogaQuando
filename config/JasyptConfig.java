package com.agendagamer.api.config;

import org.jasypt.encryption.pbe.StandardPBEStringEncryptor;
import org.jasypt.salt.StringFixedSaltGenerator;
import org.springframework.beans.factory.annotation.Value;
import java.nio.charset.StandardCharsets;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class JasyptConfig {
  /** Criptografia de senhas, preservando a configuração já utilizada pelo projeto. */
  @Bean("passwordEncryptor")
  public StandardPBEStringEncryptor passwordEncryptor(
      @Value("${JASYPT_PASSWORD:5}") String password,
      @Value("${JASYPT_SALT:JQ26Salt}") String salt) {
    return createEncryptor(password, salt);
  }

  /** Criptografia reversível dos dados pessoais armazenados no banco. */
  @Bean("personalDataEncryptor")
  public StandardPBEStringEncryptor personalDataEncryptor(
      @Value("${JASYPT_DATA_PASSWORD:${JASYPT_PASSWORD:5}}") String password,
      @Value("${JASYPT_DATA_SALT:${JASYPT_SALT:JQ26Salt}}") String salt) {
    return createEncryptor(password, salt);
  }

  private StandardPBEStringEncryptor createEncryptor(String password, String salt) {
    if (salt == null || salt.getBytes(StandardCharsets.UTF_8).length < 8) {
      throw new IllegalArgumentException("O salt Jasypt precisa ter pelo menos 8 bytes UTF-8 para PBEWithMD5AndDES.");
    }
    StandardPBEStringEncryptor encryptor = new StandardPBEStringEncryptor();
    encryptor.setAlgorithm("PBEWithMD5AndDES");
    encryptor.setPassword(password);
    encryptor.setSaltGenerator(new StringFixedSaltGenerator(salt));
    return encryptor;
  }

  /** Leitor do padrão antigo com salt aleatório, usado para validar senhas já cadastradas. */
  @Bean("legacyPasswordEncryptor")
  public StandardPBEStringEncryptor legacyPasswordEncryptor(
      @Value("${JASYPT_PASSWORD:5}") String password) {
    StandardPBEStringEncryptor encryptor = new StandardPBEStringEncryptor();
    encryptor.setAlgorithm("PBEWithMD5AndDES");
    encryptor.setPassword(password);
    return encryptor;
  }
}
