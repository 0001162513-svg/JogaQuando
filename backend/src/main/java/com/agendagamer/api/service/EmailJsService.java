package com.agendagamer.api.service;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/** Envia e-mails transacionais pelo EmailJS usando a API REST no backend. */
@Service
public class EmailJsService {
  private static final Logger log = LoggerFactory.getLogger(EmailJsService.class);
  private static final long MIN_INTERVAL_MILLIS = 1_000L;

  private final boolean enabled;
  private final String apiUrl;
  private final String publicKey;
  private final String privateKey;
  private final String verificationServiceId;
  private final String verificationTemplateId;
  private final String recoveryServiceId;
  private final String recoveryTemplateId;
  private final HttpClient httpClient;
  private long lastRequestAt;

  public EmailJsService(
      @Value("${jogaquando.emailjs.enabled:false}") boolean enabled,
      @Value("${jogaquando.emailjs.api-url:https://api.emailjs.com/api/v1.0/email/send}") String apiUrl,
      @Value("${jogaquando.emailjs.public-key:}") String publicKey,
      @Value("${jogaquando.emailjs.private-key:}") String privateKey,
      @Value("${jogaquando.emailjs.verification.service-id:}") String verificationServiceId,
      @Value("${jogaquando.emailjs.verification.template-id:}") String verificationTemplateId,
      @Value("${jogaquando.emailjs.recovery.service-id:}") String recoveryServiceId,
      @Value("${jogaquando.emailjs.recovery.template-id:}") String recoveryTemplateId) {
    this.enabled = enabled;
    this.apiUrl = clean(apiUrl);
    this.publicKey = clean(publicKey);
    this.privateKey = clean(privateKey);
    this.verificationServiceId = clean(verificationServiceId);
    this.verificationTemplateId = clean(verificationTemplateId);
    this.recoveryServiceId = clean(recoveryServiceId);
    this.recoveryTemplateId = clean(recoveryTemplateId);
    this.httpClient = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(10))
        .build();
  }

  public boolean isVerificationConfigured() {
    return enabled && allPresent(apiUrl, publicKey, privateKey,
        verificationServiceId, verificationTemplateId);
  }

  public boolean isRecoveryConfigured() {
    return enabled && allPresent(apiUrl, publicKey, privateKey,
        recoveryServiceId, recoveryTemplateId);
  }

  /** Retorna true apenas quando o EmailJS respondeu com HTTP 2xx. */
  public boolean sendVerificationEmail(String email, String name, String token) {
    if (!isVerificationConfigured()) return false;
    Map<String, String> params = new LinkedHashMap<>();
    params.put("to_email", clean(email));
    params.put("to_name", defaultName(name));
    params.put("codigo_verificacao", clean(token));
    // O banco atual mantém tokenValidade por 24 horas.
    params.put("validade_codigo", "24 horas");
    return send(verificationServiceId, verificationTemplateId, params, "verificação");
  }

  /**
   * Reutiliza o template atual de recuperação. O valor pode ser a chave permanente
   * (primeiro acesso) ou o token temporário de redefinição por e-mail.
   */
  public boolean sendRecoveryKeyEmail(String email, String name, String recoveryKey) {
    if (!isRecoveryConfigured()) return false;
    Map<String, String> params = new LinkedHashMap<>();
    params.put("to_email", clean(email));
    params.put("to_name", defaultName(name));
    params.put("chave_recuperacao", clean(recoveryKey));
    return send(recoveryServiceId, recoveryTemplateId, params, "chave de recuperação");
  }

  private synchronized boolean send(String serviceId, String templateId,
                                    Map<String, String> templateParams, String purpose) {
    try {
      waitForRateLimit();
      String payload = "{" +
          "\"service_id\":" + json(serviceId) + "," +
          "\"template_id\":" + json(templateId) + "," +
          "\"user_id\":" + json(publicKey) + "," +
          "\"accessToken\":" + json(privateKey) + "," +
          "\"template_params\":" + jsonObject(templateParams) +
          "}";

      HttpRequest request = HttpRequest.newBuilder(URI.create(apiUrl))
          .timeout(Duration.ofSeconds(20))
          .header("Content-Type", "application/json")
          .header("Accept", "application/json, text/plain")
          .POST(HttpRequest.BodyPublishers.ofString(payload, StandardCharsets.UTF_8))
          .build();
      HttpResponse<String> response = httpClient.send(request,
          HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
      if (response.statusCode() >= 200 && response.statusCode() < 300) {
        log.info("Solicitação de e-mail transacional aceita pelo EmailJS: {}", purpose);
        return true;
      }
      // Não registrar corpo da requisição, tokens, chaves ou dados pessoais no log.
      log.warn("EmailJS recusou o envio de {} (HTTP {}).", purpose, response.statusCode());
      return false;
    } catch (InterruptedException exception) {
      Thread.currentThread().interrupt();
      log.warn("Envio de {} ao EmailJS foi interrompido.", purpose);
      return false;
    } catch (IOException | IllegalArgumentException exception) {
      log.warn("Não foi possível enviar {} pelo EmailJS ({}).",
          purpose, exception.getClass().getSimpleName());
      return false;
    }
  }

  private void waitForRateLimit() throws InterruptedException {
    long now = System.currentTimeMillis();
    long wait = MIN_INTERVAL_MILLIS - (now - lastRequestAt);
    if (lastRequestAt > 0 && wait > 0) Thread.sleep(wait);
    lastRequestAt = System.currentTimeMillis();
  }

  private static String jsonObject(Map<String, String> values) {
    StringBuilder result = new StringBuilder("{");
    boolean first = true;
    for (Map.Entry<String, String> entry : values.entrySet()) {
      if (!first) result.append(',');
      first = false;
      result.append(json(entry.getKey())).append(':').append(json(entry.getValue()));
    }
    return result.append('}').toString();
  }

  private static String json(String value) {
    if (value == null) return "null";
    StringBuilder result = new StringBuilder(value.length() + 2).append('"');
    for (int i = 0; i < value.length(); i++) {
      char ch = value.charAt(i);
      switch (ch) {
        case '"' -> result.append("\\\"");
        case '\\' -> result.append("\\\\");
        case '\b' -> result.append("\\b");
        case '\f' -> result.append("\\f");
        case '\n' -> result.append("\\n");
        case '\r' -> result.append("\\r");
        case '\t' -> result.append("\\t");
        default -> {
          if (ch < 0x20) result.append(String.format("\\u%04x", (int) ch));
          else result.append(ch);
        }
      }
    }
    return result.append('"').toString();
  }

  private static boolean allPresent(String... values) {
    for (String value : values) if (value == null || value.isBlank()) return false;
    return true;
  }

  private static String clean(String value) { return value == null ? "" : value.trim(); }
  private static String defaultName(String value) {
    String name = clean(value);
    return name.isBlank() ? "Pessoa usuária" : name;
  }
}
