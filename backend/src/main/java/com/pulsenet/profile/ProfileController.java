package com.pulsenet.profile;

import com.pulsenet.profile.ProfileDtos.ImageRequest;
import com.pulsenet.profile.ProfileDtos.ProfileResponse;
import com.pulsenet.profile.ProfileDtos.UpdateProfileRequest;
import com.pulsenet.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/users")
@Tag(name = "Users")
public class ProfileController {

  private final ProfileService profiles;
  private final CurrentUser currentUser;

  public ProfileController(ProfileService profiles, CurrentUser currentUser) {
    this.profiles = profiles;
    this.currentUser = currentUser;
  }

  @Operation(summary = "Public profile, plus the relationship to the signed-in viewer")
  @GetMapping("/{username}")
  public ProfileResponse get(@PathVariable String username) {
    return profiles.view(username, currentUser.idOrNull());
  }

  @Operation(summary = "Edit the own profile")
  @PutMapping("/me")
  public ProfileResponse update(@Valid @RequestBody UpdateProfileRequest body) {
    return profiles.update(currentUser.id(), body);
  }

  @Operation(summary = "Use an uploaded image as profile picture")
  @PutMapping("/me/avatar")
  public ProfileResponse setAvatar(@Valid @RequestBody ImageRequest body) {
    return profiles.changeAvatar(currentUser.id(), body.mediaId());
  }

  @Operation(summary = "Remove the profile picture")
  @DeleteMapping("/me/avatar")
  public ProfileResponse removeAvatar() {
    return profiles.changeAvatar(currentUser.id(), null);
  }

  @Operation(summary = "Use an uploaded image as cover")
  @PutMapping("/me/cover")
  public ProfileResponse setCover(@Valid @RequestBody ImageRequest body) {
    return profiles.changeCover(currentUser.id(), body.mediaId());
  }

  @Operation(summary = "Remove the cover image")
  @DeleteMapping("/me/cover")
  public ProfileResponse removeCover() {
    return profiles.changeCover(currentUser.id(), null);
  }
}
