package com.pulsenet.profile;

import com.fasterxml.jackson.annotation.JsonUnwrapped;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public final class ProfileDtos {

  private ProfileDtos() {}

  public record ProfileResponse(
      @JsonUnwrapped PublicProfile profile,
      @Schema(description = "Relationship to the viewer; null for anonymous visitors")
          Relationship viewer) {}

  public record Relationship(boolean isMe, boolean following, boolean followsYou, boolean blocked) {
    public static final Relationship SELF = new Relationship(true, false, false, false);
  }

  public record UpdateProfileRequest(
      @NotBlank(message = "Enter a display name")
          @Size(max = 50, message = "Use at most 50 characters")
          String displayName,
      @Size(max = 280, message = "Use at most 280 characters") String bio,
      @Size(max = 60, message = "Use at most 60 characters") String location,
      @Size(max = 200, message = "Use at most 200 characters")
          @Pattern(regexp = "^$|^https?://[^\\s<>\"]+$", message = "Start with http:// or https://")
          String website) {

    public UpdateProfileRequest {
      displayName = displayName == null ? null : displayName.strip();
      bio = bio == null ? "" : bio.strip();
      location = location == null ? "" : location.strip();
      website = website == null ? "" : website.strip();
    }
  }

  public record ImageRequest(@NotNull(message = "Choose an image") UUID mediaId) {}
}
