package dev.chainguard.config;

import jakarta.validation.constraints.NotNull;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.nio.file.Path;

@Validated
@ConfigurationProperties("chainguard.security")
public record SecurityProperties(@NotNull Path writeTokenFile) {}
