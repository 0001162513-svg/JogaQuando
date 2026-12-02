package com.agendagamer.api.service;

import static org.junit.jupiter.api.Assertions.*;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.file.Path;
import java.util.Set;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;
import com.agendagamer.api.exception.ApiException;

class UploadStorageServiceTest {
  @TempDir Path temp;

  @Test void acceptsRealPngAndStoresIt() throws Exception {
    BufferedImage image = new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB);
    ByteArrayOutputStream output = new ByteArrayOutputStream();
    ImageIO.write(image, "png", output);
    MockMultipartFile file = new MockMultipartFile("arquivo", "foto.png", "image/png", output.toByteArray());
    UploadStorageService service = new UploadStorageService(temp.toString());
    String saved = service.store(file, Set.of(".jpg", ".jpeg", ".png"));
    assertTrue(saved.startsWith("/uploads/"));
    assertTrue(java.nio.file.Files.exists(temp.resolve(saved.substring("/uploads/".length()))));
  }

  @Test void rejectsTextDisguisedAsJpeg() {
    MockMultipartFile file = new MockMultipartFile("arquivo", "foto.jpg", "image/jpeg", "not an image".getBytes());
    UploadStorageService service = new UploadStorageService(temp.toString());
    assertThrows(ApiException.class, () -> service.store(file, Set.of(".jpg", ".jpeg", ".png", ".mp4")));
  }

  @Test void rejectsMp4ThatOnlyContainsAFileTypeHeader() {
    byte[] fakeMp4 = new byte[] {
        0, 0, 0, 16, 'f', 't', 'y', 'p', 'i', 's', 'o', 'm', 0, 0, 0, 0
    };
    MockMultipartFile file = new MockMultipartFile("arquivo", "video.mp4", "video/mp4", fakeMp4);
    UploadStorageService service = new UploadStorageService(temp.toString());
    assertThrows(ApiException.class, () -> service.store(file, Set.of(".mp4")));
  }

  @Test void acceptsMp4WithValidTopLevelBoxes() {
    byte[] ftyp = new byte[] {0,0,0,16,'f','t','y','p','i','s','o','m',0,0,0,0};
    byte[] moov = new byte[] {0,0,0,9,'m','o','o','v',1};
    byte[] mdat = new byte[] {0,0,0,9,'m','d','a','t',1};
    byte[] video = new byte[ftyp.length + moov.length + mdat.length];
    System.arraycopy(ftyp, 0, video, 0, ftyp.length);
    System.arraycopy(moov, 0, video, ftyp.length, moov.length);
    System.arraycopy(mdat, 0, video, ftyp.length + moov.length, mdat.length);
    MockMultipartFile file = new MockMultipartFile("arquivo", "video.mp4", "video/mp4", video);
    UploadStorageService service = new UploadStorageService(temp.toString());
    assertTrue(service.store(file, Set.of(".mp4")).startsWith("/uploads/"));
  }

  @Test void rejectsFilesLargerThanTenMegabytes() {
    byte[] tooLarge = new byte[10 * 1024 * 1024 + 1];
    MockMultipartFile file = new MockMultipartFile("arquivo", "foto.png", "image/png", tooLarge);
    UploadStorageService service = new UploadStorageService(temp.toString());
    assertThrows(ApiException.class, () -> service.store(file, Set.of(".png")));
  }
}
