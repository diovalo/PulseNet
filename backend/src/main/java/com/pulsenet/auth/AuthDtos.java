package com.pulsenet.auth;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.Locale;

public final class AuthDtos {

  private AuthDtos() {}

  public record RegisterRequest(
      @Schema(example = "lena_brandt")
          @NotBlank(message = "Choose a username")
          @Pattern(
              regexp = "[A-Za-z0-9_]{3,30}",
              message = "Use 3-30 letters, digits or underscores")
          String username,
      @Schema(example = "lena@example.org")
          @NotBlank(message = "Enter your e-mail address")
          @Email(message = "Enter a valid e-mail address")
          @Size(max = 254)
          String email,
      @Schema(example = "Lena Brandt")
          @NotBlank(message = "Enter a display name")
          @Size(max = 50, message = "Use at most 50 characters")
          String displayName,
      @Schema(example = "correct-horse-battery")
          @NotBlank(message = "Choose a password")
          @Size(min = 10, max = 72, message = "Use 10-72 characters")
          @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
          String password) {

    public RegisterRequest {
      username = username == null ? null : username.strip().toLowerCase(Locale.ROOT);
      email = email == null ? null : email.strip().toLowerCase(Locale.ROOT);
      displayName = displayName == null ? null : displayName.strip();
    }

    @Override
    public String toString() {
      return "RegisterRequest[username=" + username + "]";
    }
  }

  public record LoginRequest(
      @Schema(description = "Username or e-mail address", example = "demo")
          @NotBlank(message = "Enter your username or e-mail address")
          @Size(max = 254)
          String login,
      @NotBlank(message = "Enter your password")
          @Size(max = 72, message = "Use at most 72 characters")
          @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
          String password) {

    public LoginRequest {
      login = login == null ? null : login.strip().toLowerCase(Locale.ROOT);
    }

    @Override
    public String toString() {
      return "LoginRequest[redacted]";
    }
  }

  public record ChangePasswordRequest(
      @NotBlank(message = "Enter your current password") @Size(max = 72) String currentPassword,
      @NotBlank(message = "Choose a new password")
          @Size(min = 10, max = 72, message = "Use 10-72 characters")
          String newPassword) {
    @Override
    public String toString() {
      return "ChangePasswordRequest[redacted]";
    }
  }

  public record DeactivateRequest(
      @NotBlank(message = "Enter your password to confirm") @Size(max = 72) String password) {
    @Override
    public String toString() {
      return "DeactivateRequest[redacted]";
    }
  }

  /** The refresh token is not part of the body; it travels in an HttpOnly cookie. */
  public record TokenResponse(String accessToken, Instant expiresAt, CurrentUserResponse user) {
    @Override
    public String toString() {
      return "TokenResponse[redacted]";
    }
  }

  public record CurrentUserResponse(
      long id,
      String username,
      String email,
      String displayName,
      String avatarUrl,
      List<String> roles) {}
}
