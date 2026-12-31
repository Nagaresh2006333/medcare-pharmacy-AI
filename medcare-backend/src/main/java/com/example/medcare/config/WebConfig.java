package com.example.medcare.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.nio.file.Path;

@Configuration
public class WebConfig implements WebMvcConfigurer {

    @Value("${medcare.upload.dir:uploads}")
    private String uploadDir;

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        String configuredPath = Path.of(uploadDir).toAbsolutePath().normalize().toUri().toString();
        if (!configuredPath.endsWith("/")) {
            configuredPath = configuredPath + "/";
        }
        registry.addResourceHandler("/uploads/**")
                .addResourceLocations(configuredPath, "file:uploads/", "file:medcare-backend/uploads/");
    }
}
