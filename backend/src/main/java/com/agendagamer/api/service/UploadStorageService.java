package com.agendagamer.api.service;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import javax.imageio.ImageIO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import com.agendagamer.api.exception.ApiException;

/**
 * Armazena arquivos localmente no desenvolvimento ou no Supabase Storage em produção.
 * O service-role key permanece exclusivamente no back-end; nunca é enviado ao navegador.
 */
@Service
public class UploadStorageService {
  private static final long MAX_BYTES = 10L * 1024L * 1024L;
  private final Path root;
  private final boolean supabaseEnabled;
  private final String supabaseUrl;
  private final String serviceRoleKey;
  private final String bucket;
  private final HttpClient http;

  @Autowired
  public UploadStorageService(
      @Value("${jogaquando.upload-dir:uploads}") String directory,
      @Value("${jogaquando.storage.provider:local}") String provider,
      @Value("${jogaquando.storage.supabase-url:}") String supabaseUrl,
      @Value("${jogaquando.storage.supabase-service-role-key:}") String serviceRoleKey,
      @Value("${jogaquando.storage.supabase-bucket:jogaquando-media}") String bucket) {
    this(directory, provider, supabaseUrl, serviceRoleKey, bucket,
        HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build());
  }

  /** Construtor simples mantido para os testes locais de validação de arquivos. */
  public UploadStorageService(String directory) {
    this(directory, "local", "", "", "jogaquando-media",
        HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build());
  }

  UploadStorageService(String directory, String provider, String supabaseUrl,
                       String serviceRoleKey, String bucket, HttpClient http) {
    this.root = Path.of(directory).toAbsolutePath().normalize();
    this.supabaseEnabled = "supabase".equalsIgnoreCase(provider);
    this.supabaseUrl = supabaseUrl == null ? "" : supabaseUrl.replaceAll("/+$", "");
    this.serviceRoleKey = serviceRoleKey == null ? "" : serviceRoleKey;
    this.bucket = bucket == null || bucket.isBlank() ? "jogaquando-media" : bucket.trim();
    this.http = http;

    if (supabaseEnabled && (this.supabaseUrl.isBlank() || this.serviceRoleKey.isBlank())) {
      throw new IllegalStateException("Configure SUPABASE_URL e SUPABASE_SERVICE_ROLE_KEY para usar o Supabase Storage.");
    }
  }

  public String store(MultipartFile file, Set<String> allowedExtensions) {
    if (file == null || file.isEmpty()) return null;
    if (file.getSize() > MAX_BYTES) throw ApiException.badRequest("O arquivo deve ter no máximo 10 MB");

    String original = file.getOriginalFilename() == null ? "" : file.getOriginalFilename();
    int dot = original.lastIndexOf('.');
    if (dot < 0) throw ApiException.badRequest("O arquivo precisa ter uma extensão válida");
    String extension = original.substring(dot).toLowerCase(Locale.ROOT);
    if (!allowedExtensions.contains(extension)) {
      throw ApiException.badRequest("Formato não permitido. Use JPG, PNG" + (allowedExtensions.contains(".mp4") ? " ou MP4" : "") + ".");
    }

    try {
      byte[] bytes = file.getBytes();
      if (bytes.length == 0) throw ApiException.badRequest("O arquivo está vazio.");
      if (bytes.length > MAX_BYTES) throw ApiException.badRequest("O arquivo deve ter no máximo 10 MB");
      if (!matchesSignature(extension, bytes)) throw ApiException.badRequest("O conteúdo do arquivo não corresponde ao formato informado");

      String filename = UUID.randomUUID() + extension;
      if (supabaseEnabled) return storeInSupabase(filename, extension, bytes);

      Files.createDirectories(root);
      Path destination = root.resolve(filename).normalize();
      if (!destination.startsWith(root)) throw ApiException.badRequest("Nome de arquivo inválido");
      Files.write(destination, bytes, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
      return "/uploads/" + filename;
    } catch (IOException exception) {
      throw new IllegalStateException("Não foi possível salvar o arquivo enviado", exception);
    }
  }

  private String storeInSupabase(String filename, String extension, byte[] bytes) {
    String objectPath = "media/" + filename;
    URI endpoint = URI.create(supabaseUrl + "/storage/v1/object/" + bucket + "/" + objectPath);
    HttpRequest request = HttpRequest.newBuilder(endpoint)
        .timeout(Duration.ofSeconds(45))
        .header("apikey", serviceRoleKey)
        .header("Authorization", "Bearer " + serviceRoleKey)
        .header("Content-Type", contentType(extension))
        .header("cache-control", "3600")
        .POST(HttpRequest.BodyPublishers.ofByteArray(bytes))
        .build();

    try {
      HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
      if (response.statusCode() < 200 || response.statusCode() >= 300) {
        throw new IllegalStateException("O Supabase Storage recusou o arquivo (HTTP " + response.statusCode() + "). Verifique o bucket, as permissões e o limite de tamanho.");
      }
      return supabaseUrl + "/storage/v1/object/public/" + bucket + "/" + objectPath;
    } catch (InterruptedException exception) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException("O envio ao Supabase Storage foi interrompido.", exception);
    } catch (IOException exception) {
      throw new IllegalStateException("Não foi possível conectar ao Supabase Storage.", exception);
    }
  }

  public void delete(String publicPath) {
    if (publicPath == null || publicPath.isBlank()) return;
    if (supabaseEnabled) {
      deleteFromSupabase(publicPath);
      return;
    }

    if (!publicPath.startsWith("/uploads/")) return;
    try {
      Path file = root.resolve(publicPath.substring("/uploads/".length())).normalize();
      if (file.startsWith(root)) Files.deleteIfExists(file);
    } catch (IOException ignored) {
      // A falha ao limpar um arquivo órfão não deve reverter a operação principal.
    }
  }

  private void deleteFromSupabase(String publicPath) {
    String marker = "/storage/v1/object/public/" + bucket + "/";
    int markerPosition = publicPath.indexOf(marker);
    if (markerPosition < 0) return;
    String objectPath = publicPath.substring(markerPosition + marker.length());
    if (objectPath.isBlank() || objectPath.contains("..")) return;

    String json = "{\"prefixes\":[\"" + objectPath + "\"]}";
    HttpRequest request = HttpRequest.newBuilder(URI.create(supabaseUrl + "/storage/v1/object/" + bucket))
        .timeout(Duration.ofSeconds(30))
        .header("apikey", serviceRoleKey)
        .header("Authorization", "Bearer " + serviceRoleKey)
        .header("Content-Type", "application/json")
        .method("DELETE", HttpRequest.BodyPublishers.ofString(json, StandardCharsets.UTF_8))
        .build();
    try {
      HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
      if (response.statusCode() < 200 || response.statusCode() >= 300) {
        throw new IllegalStateException("Não foi possível remover um arquivo do Supabase Storage (HTTP " + response.statusCode() + ").");
      }
    } catch (InterruptedException exception) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException("A remoção do arquivo no Supabase Storage foi interrompida.", exception);
    } catch (IOException exception) {
      throw new IllegalStateException("Não foi possível conectar ao Supabase Storage para remover um arquivo.", exception);
    }
  }

  private static String contentType(String extension) {
    return switch (extension) {
      case ".jpg", ".jpeg" -> "image/jpeg";
      case ".png" -> "image/png";
      case ".mp4" -> "video/mp4";
      default -> "application/octet-stream";
    };
  }

  /** Verifica a estrutura básica ISO-BMFF: ftyp, moov/moof e mdat válidos. */
  private static boolean isValidMp4(byte[] bytes) {
    int offset = 0;
    boolean hasFileType = false;
    boolean hasIndex = false;
    boolean hasMediaData = false;

    while (offset < bytes.length) {
      int remaining = bytes.length - offset;
      if (remaining < 8) return false;

      long boxSize = unsignedInt(bytes, offset);
      String boxType = new String(bytes, offset + 4, 4, java.nio.charset.StandardCharsets.US_ASCII);
      int headerSize = 8;

      if (boxSize == 1) {
        if (remaining < 16) return false;
        boxSize = readUnsignedLong(bytes, offset + 8);
        headerSize = 16;
      } else if (boxSize == 0) {
        boxSize = remaining;
      }

      if (boxSize < headerSize || boxSize > remaining) return false;

      if ("ftyp".equals(boxType)) {
        if (boxSize < headerSize + 8L) return false;
        String brand = new String(bytes, offset + headerSize, 4, java.nio.charset.StandardCharsets.US_ASCII);
        if (!brand.matches("[A-Za-z0-9 ]{4}")) return false;
        hasFileType = true;
      } else if ("moov".equals(boxType) || "moof".equals(boxType)) {
        hasIndex = true;
      } else if ("mdat".equals(boxType)) {
        hasMediaData = true;
      }

      offset += (int) boxSize;
    }

    return offset == bytes.length && hasFileType && hasIndex && hasMediaData;
  }

  private static long unsignedInt(byte[] bytes, int offset) {
    return ((long) (bytes[offset] & 0xFF) << 24)
        | ((long) (bytes[offset + 1] & 0xFF) << 16)
        | ((long) (bytes[offset + 2] & 0xFF) << 8)
        | (long) (bytes[offset + 3] & 0xFF);
  }

  private static long readUnsignedLong(byte[] bytes, int offset) {
    long value = 0;
    for (int i = 0; i < 8; i++) {
      if (i == 0 && (bytes[offset + i] & 0x80) != 0) return -1;
      value = (value << 8) | (bytes[offset + i] & 0xFFL);
    }
    return value;
  }

  private static boolean matchesSignature(String extension, byte[] bytes) {
    if (bytes == null || bytes.length < 8) return false;
    try {
      return switch (extension) {
        case ".jpg", ".jpeg" -> {
          boolean header = (bytes[0] & 0xFF) == 0xFF && (bytes[1] & 0xFF) == 0xD8
              && (bytes[2] & 0xFF) == 0xFF;
          BufferedImage image = header ? ImageIO.read(new ByteArrayInputStream(bytes)) : null;
          yield image != null && image.getWidth() > 0 && image.getHeight() > 0;
        }
        case ".png" -> {
          boolean header = (bytes[0] & 0xFF) == 0x89 && bytes[1] == 0x50 && bytes[2] == 0x4E
              && bytes[3] == 0x47 && bytes[4] == 0x0D && bytes[5] == 0x0A
              && bytes[6] == 0x1A && bytes[7] == 0x0A;
          BufferedImage image = header ? ImageIO.read(new ByteArrayInputStream(bytes)) : null;
          yield image != null && image.getWidth() > 0 && image.getHeight() > 0;
        }
        case ".mp4" -> isValidMp4(bytes);
        default -> false;
      };
    } catch (IOException | RuntimeException exception) {
      return false;
    }
  }
}
