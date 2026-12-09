package com.agendagamer.api.service;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class EmailJsServiceTest {
  @Test void sendsVerificationTemplateUsingExpectedEmailJsFields() throws Exception {
    AtomicReference<String> requestBody = new AtomicReference<>();
    AtomicReference<Throwable> serverFailure = new AtomicReference<>();

    try (ServerSocket server = new ServerSocket(0)) {
      Thread serverThread = new Thread(() -> {
        try (Socket socket = server.accept()) {
          socket.setSoTimeout(5_000);
          BufferedInputStream input = new BufferedInputStream(socket.getInputStream());
          ByteArrayOutputStream headerBytes = new ByteArrayOutputStream();
          int state = 0;
          while (state < 4) {
            int value = input.read();
            if (value < 0) throw new IOException("Cabeçalho HTTP terminou antes do esperado.");
            headerBytes.write(value);
            if ((state == 0 || state == 2) && value == '\r') state++;
            else if ((state == 1 || state == 3) && value == '\n') state++;
            else state = value == '\r' ? 1 : 0;
          }
          String headers = headerBytes.toString(StandardCharsets.ISO_8859_1);
          int contentLength = 0;
          for (String line : headers.split("\\r\\n")) {
            if (line.toLowerCase().startsWith("content-length:")) {
              contentLength = Integer.parseInt(line.substring(line.indexOf(':') + 1).trim());
            }
          }
          byte[] body = input.readNBytes(contentLength);
          requestBody.set(new String(body, StandardCharsets.UTF_8));
          byte[] response = "OK".getBytes(StandardCharsets.UTF_8);
          socket.getOutputStream().write(("HTTP/1.1 200 OK\r\nContent-Type: text/plain\r\nContent-Length: "
              + response.length + "\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.ISO_8859_1));
          socket.getOutputStream().write(response);
          socket.getOutputStream().flush();
        } catch (Throwable error) {
          serverFailure.set(error);
        }
      });
      serverThread.start();

      EmailJsService service = new EmailJsService(true,
          "http://127.0.0.1:" + server.getLocalPort() + "/send",
          "public-test-key", "private-test-key",
          "service-verificacao", "template-verificacao",
          "service-recuperacao", "template-recuperacao");
      assertTrue(service.sendVerificationEmail("player@example.com", "Player Teste", "CODE-123"));
      serverThread.join(5_000);
      assertTrue(!serverThread.isAlive(), "Servidor de teste não encerrou a tempo.");
      if (serverFailure.get() != null) throw new AssertionError(serverFailure.get());
    }

    assertTrue(requestBody.get().contains("\"service_id\":\"service-verificacao\""));
    assertTrue(requestBody.get().contains("\"template_id\":\"template-verificacao\""));
    assertTrue(requestBody.get().contains("\"codigo_verificacao\":\"CODE-123\""));
    assertTrue(requestBody.get().contains("\"validade_codigo\":\"24 horas\""));
    assertTrue(requestBody.get().contains("\"accessToken\":\"private-test-key\""));
  }

  @Test void sendsRecoveryTemplateUsingItsOwnServiceAndTemplate() throws Exception {
    AtomicReference<String> requestBody = new AtomicReference<>();
    AtomicReference<Throwable> serverFailure = new AtomicReference<>();

    try (ServerSocket server = new ServerSocket(0)) {
      Thread serverThread = new Thread(() -> {
        try (Socket socket = server.accept()) {
          socket.setSoTimeout(5_000);
          BufferedInputStream input = new BufferedInputStream(socket.getInputStream());
          ByteArrayOutputStream headerBytes = new ByteArrayOutputStream();
          int state = 0;
          while (state < 4) {
            int value = input.read();
            if (value < 0) throw new IOException("Cabeçalho HTTP terminou antes do esperado.");
            headerBytes.write(value);
            if ((state == 0 || state == 2) && value == '\r') state++;
            else if ((state == 1 || state == 3) && value == '\n') state++;
            else state = value == '\r' ? 1 : 0;
          }
          String headers = headerBytes.toString(StandardCharsets.ISO_8859_1);
          int contentLength = 0;
          for (String line : headers.split("\\r\\n")) {
            if (line.toLowerCase().startsWith("content-length:")) {
              contentLength = Integer.parseInt(line.substring(line.indexOf(':') + 1).trim());
            }
          }
          requestBody.set(new String(input.readNBytes(contentLength), StandardCharsets.UTF_8));
          byte[] response = "OK".getBytes(StandardCharsets.UTF_8);
          socket.getOutputStream().write(("HTTP/1.1 200 OK\r\nContent-Type: text/plain\r\nContent-Length: "
              + response.length + "\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.ISO_8859_1));
          socket.getOutputStream().write(response);
          socket.getOutputStream().flush();
        } catch (Throwable error) {
          serverFailure.set(error);
        }
      });
      serverThread.start();

      EmailJsService service = new EmailJsService(true,
          "http://127.0.0.1:" + server.getLocalPort() + "/send",
          "public-test-key", "private-test-key",
          "service-verificacao", "template-verificacao",
          "service-recuperacao", "template-recuperacao");
      assertTrue(service.sendRecoveryKeyEmail("player@example.com", "Player Teste", "RECOVERY-ABC-123"));
      serverThread.join(5_000);
      assertTrue(!serverThread.isAlive(), "Servidor de teste não encerrou a tempo.");
      if (serverFailure.get() != null) throw new AssertionError(serverFailure.get());
    }

    assertTrue(requestBody.get().contains("\"service_id\":\"service-recuperacao\""));
    assertTrue(requestBody.get().contains("\"template_id\":\"template-recuperacao\""));
    assertTrue(requestBody.get().contains("\"chave_recuperacao\":\"RECOVERY-ABC-123\""));
    assertTrue(requestBody.get().contains("\"accessToken\":\"private-test-key\""));
  }

  @Test void doesNotCallEmailJsWhenDisabled() {
    EmailJsService service = new EmailJsService(false,
        "http://127.0.0.1:1/send", "public", "private",
        "service-verificacao", "template-verificacao",
        "service-recuperacao", "template-recuperacao");

    assertFalse(service.sendVerificationEmail("player@example.com", "Player", "123"));
    assertFalse(service.sendRecoveryKeyEmail("player@example.com", "Player", "RECOVERY-KEY"));
  }
}
