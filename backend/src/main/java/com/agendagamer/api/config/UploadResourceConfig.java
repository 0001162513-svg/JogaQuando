package com.agendagamer.api.config;

import java.nio.file.Path;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class UploadResourceConfig implements WebMvcConfigurer {
  @Value("${jogaquando.upload-dir:uploads}")
  private String uploadDirectory;

  @Value("${jogaquando.storage.provider:local}")
  private String storageProvider;

  @Override
  public void addResourceHandlers(ResourceHandlerRegistry registry) {
    if (!"local".equalsIgnoreCase(storageProvider)) return;
    String location = Path.of(uploadDirectory).toAbsolutePath().normalize().toUri().toString();
    if (!location.endsWith("/")) location += "/";
    registry.addResourceHandler("/uploads/**").addResourceLocations(location);
  }
}
