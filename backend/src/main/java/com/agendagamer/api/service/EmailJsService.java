package com.agendagamer.api.service;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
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
    return recoveryConfigurationProblems().isEmpty();
  }

  /** Informa apenas nomes das variáveis ausentes, nunca seus valores. */
  public List<String> recoveryConfigurationProblems() {
    List<String> missing = new ArrayList<>();
    if (!enabled) missing.add("EMAILJS_ENABLED");
    if (apiUrl.isBlank()) missing.add("EMAILJS_API_URL");
    if (publicKey.isBlank()) missing.add("EMAILJS_PUBLIC_KEY");
    if (privateKey.isBlank()) missing.add("EMAILJS_PRIVATE_KEY");
    if (recoveryServiceId.isBlank()) missing.add("EMAILJS_RECOVERY_SERVICE_ID");
    if (recoveryTemplateId.isBlank()) missing.add("EMAILJS_RECOVERY_TEMPLATE_ID");
    return List.copyOf(missing);
  }

  public enum DeliveryStatus {
    ACCEPTED, NOT_CONFIGURED, REJECTED, NETWORK_ERROR, INTERRUPTED, INVALID_CONFIGURATION
  }

  public record DeliveryResult(DeliveryStatus status, Integer httpStatus, String details) {
    public boolean accepted() { return status == DeliveryStatus.ACCEPTED; }
  }

  /** Retorna true apenas quando o EmailJS respondeu com HTTP 2xx. */
  public boolean sendVerificationEmail(String email, String name, String token) {
    Map<String, String> params = new LinkedHashMap<>();
    params.put("to_email", clean(email));
    params.put("to_name", defaultName(name));
    params.put("codigo_verificacao", clean(token));
    params.put("validade_codigo", "24 horas");
    return send(verificationServiceId, verificationTemplateId, params, "verificação",
        shortDiagnosticId(), "EMAILJS_ENABLED", "EMAILJS_API_URL", "EMAILJS_PUBLIC_KEY",
        "EMAILJS_PRIVATE_KEY", "EMAILJS_VERIFICATION_SERVICE_ID",
        "EMAILJS_VERIFICATION_TEMPLATE_ID").accepted();
  }

  /**
   * Mantém a assinatura usada pelo fluxo da chave de primeiro acesso.
   * O envio continua usando o template atual e o campo chave_recuperacao.
   */
  public boolean sendRecoveryKeyEmail(String email, String name, String recoveryKey) {
    return sendRecoveryKeyEmailWithDiagnostics(email, name, recoveryKey, shortDiagnosticId()).accepted();
  }

  /**
   * Mesmo template EmailJS da chave de recuperação. O argumento recoveryKey recebe
   * o token temporário no fluxo de redefinição por e-mail.
   */
  public DeliveryResult sendRecoveryKeyEmailWithDiagnostics(
      String email, String name, String recoveryKey, String diagnosticId) {
    Map<String, String> params = new LinkedHashMap<>();
    params.put("to_email", clean(email));
    params.put("to_name", defaultName(name));
    params.put("chave_recuperacao", clean(recoveryKey));
    return send(recoveryServiceId, recoveryTemplateId, params, "recuperação de senha",
        diagnosticId, "EMAILJS_ENABLED", "EMAILJS_API_URL", "EMAILJS_PUBLIC_KEY",
        "EMAILJS_PRIVATE_KEY", "EMAILJS_RECOVERY_SERVICE_ID", "EMAILJS_RECOVERY_TEMPLATE_ID");
  }

  private synchronized DeliveryResult send(String serviceId, String templateId,
                                           Map<String, String> templateParams, String purpose,
                                           String diagnosticId) {
    List<String> missing = new ArrayList<>();
    if (!enabled) missing.add("EMAILJS_ENABLED");
    if (apiUrl.isBlank()) missing.add("EMAILJS_API_URL");
    if (publicKey.isBlank()) missing.add("EMAILJS_PUBLIC_KEY");
    if (privateKey.isBlank()) missing.add("EMAILJS_PRIVATE_KEY");
    if (serviceId == null || serviceId.isBlank()) {
      missing.add(purpose.equals("verificação")
          ? "EMAILJS_VERIFICATION_SERVICE_ID" : "EMAILJS_RECOVERY_SERVICE_ID");
    }
    if (templateId == null || templateId.isBlank()) {
      missing.add(purpose.equals("verificação")
          ? "EMAILJS_VERIFICATION_TEMPLATE_ID" : "EMAILJS_RECOVERY_TEMPLATE_ID");
    }
    if (!missing.isEmpty()) {
      String names = String.join(", ", missing);
      log.warn("[{}] EmailJS não configurado para {}. Variáveis ausentes ou desativadas: {}",
          diagnosticId, purpose, names);
      return new DeliveryResult(DeliveryStatus.NOT_CONFIGURED, null, names);
    }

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
        log.info("[{}] EmailJS aceitou o envio de {} (HTTP {}).",
            diagnosticId, purpose, response.statusCode());
        return new DeliveryResult(DeliveryStatus.ACCEPTED, response.statusCode(), null);
      }
      String providerDetail = safeProviderDetail(response.body());
      log.warn("[{}] EmailJS recusou {} (HTTP {}). Resposta do provedor: {}",
          diagnosticId, purpose, response.statusCode(), providerDetail);
      return new DeliveryResult(DeliveryStatus.REJECTED, response.statusCode(), null);
    } catch (InterruptedException exception) {
      Thread.currentThread().interrupt();
      log.warn("[{}] Envio de {} ao EmailJS foi interrompido.", diagnosticId, purpose);
      return new DeliveryResult(DeliveryStatus.INTERRUPTED, null, null);
    } catch (IOException exception) {
      log.warn("[{}] Falha de comunicação com EmailJS ao enviar {} ({}).",
          diagnosticId, purpose, exception.getClass().getSimpleName());
      return new DeliveryResult(DeliveryStatus.NETWORK_ERROR, null,
          exception.getClass().getSimpleName());
    } catch (IllegalArgumentException exception) {
      log.warn("[{}] Configuração inválida ao enviar {} pelo EmailJS ({}).",
          diagnosticId, purpose, exception.getClass().getSimpleName());
      return new DeliveryResult(DeliveryStatus.INVALID_CONFIGURATION, null,
          exception.getClass().getSimpleName());
    }
  }

  private static String safeProviderDetail(String body) {
    if (body == null || body.isBlank()) return "resposta sem detalhes";
    String compact = body.replaceAll("[\\r\\n\\t]+", " ").trim()
        .replaceAll("(?i)[A-Z0-9._%+-]+@[A-Z0-9.-]+\\.[A-Z]{2,}", "[e-mail ocultado]");
    return compact.substring(0, Math.min(compact.length(), 240));
  }

  private static String shortDiagnosticId() {
    return UUID.randomUUID().toString().substring(0, 8).toUpperCase();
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
