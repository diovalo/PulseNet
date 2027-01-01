package com.pulsenet.follow;

import com.pulsenet.common.web.CursorPage;
import com.pulsenet.profile.ProfileDtos.Relationship;
import com.pulsenet.profile.UserSummary;
import com.pulsenet.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.List;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/users")
@Tag(name = "Relationships")
public class FollowController {

  private final FollowService follows;
  private final CurrentUser currentUser;

  public FollowController(FollowService follows, CurrentUser currentUser) {
    this.follows = follows;
    this.currentUser = currentUser;
  }

  @Operation(summary = "Follow a user (idempotent)")
  @PostMapping("/{id:\\d+}/follow")
  public Relationship follow(@PathVariable long id) {
    return follows.follow(currentUser.id(), id);
  }

  @Operation(summary = "Unfollow a user (idempotent)")
  @DeleteMapping("/{id:\\d+}/follow")
  public Relationship unfollow(@PathVariable long id) {
    return follows.unfollow(currentUser.id(), id);
  }

  @Operation(summary = "Block a user; ends follows in both directions")
  @PostMapping("/{id:\\d+}/block")
  public Relationship block(@PathVariable long id) {
    return follows.block(currentUser.id(), id);
  }

  @Operation(summary = "Unblock a user")
  @DeleteMapping("/{id:\\d+}/block")
  public Relationship unblock(@PathVariable long id) {
    return follows.unblock(currentUser.id(), id);
  }

  @Operation(summary = "Followers, newest first")
  @GetMapping("/{username}/followers")
  public CursorPage<UserSummary> followers(
      @PathVariable String username,
      @RequestParam(required = false) Long cursor,
      @RequestParam(defaultValue = "20") @Min(1) @Max(CursorPage.MAX_LIMIT) int limit) {
    return follows.followers(username, currentUser.idOrNull(), cursor, limit);
  }

  @Operation(summary = "Followed accounts, newest first")
  @GetMapping("/{username}/following")
  public CursorPage<UserSummary> following(
      @PathVariable String username,
      @RequestParam(required = false) Long cursor,
      @RequestParam(defaultValue = "20") @Min(1) @Max(CursorPage.MAX_LIMIT) int limit) {
    return follows.following(username, currentUser.idOrNull(), cursor, limit);
  }

  @Operation(summary = "Accounts blocked by the signed-in user")
  @GetMapping("/me/blocks")
  public List<UserSummary> blocks() {
    return follows.blocked(currentUser.id());
  }

  @Operation(summary = "Accounts you may want to follow")
  @GetMapping("/suggestions")
  public List<UserSummary> suggestions(
      @RequestParam(defaultValue = "5") @Min(1) @Max(20) int limit) {
    return follows.suggestions(currentUser.id(), limit);
  }
}
