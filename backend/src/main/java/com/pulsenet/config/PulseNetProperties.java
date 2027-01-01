package com.pulsenet.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** All application-specific settings, validated at start-up. */
@Validated
@ConfigurationProperties("pulsenet")
public record PulseNetProperties(
    @NotNull @Valid Security security,
    @NotNull @Valid RateLimit rateLimit,
    @NotNull @Valid Cache cache,
    @NotNull @Valid Media media,
    @NotNull BootstrapAdmin bootstrapAdmin,
    @NotNull Seed seed) {

  public record Security(
      String jwtSecret,
      @NotNull String issuer,
      @NotNull Duration accessTokenTtl,
      @NotNull Duration refreshTokenTtl,
      @NotNull Duration refreshReuseGrace,
      boolean cookieSecure,
      @NotNull List<String> allowedOrigins) {}

  public record RateLimit(
      boolean enabled,
      @Positive int loginAttempts,
      @Positive int registrations,
      @Positive int refreshes,
      @NotNull Duration window) {}

  public record Cache(
      boolean enabled, @NotNull Duration defaultTtl, @NotNull Map<String, Duration> ttl) {}

  public record Media(@NotNull Path directory, @Positive long maxPixels, @Positive int maxEdge) {}

  public record BootstrapAdmin(String username, String email, String password) {}

  /** {@code anchor} fixes "now" for the generator; when absent the current time is used. */
  public record Seed(String profile, String password, long randomSeed, Instant anchor) {}
}
