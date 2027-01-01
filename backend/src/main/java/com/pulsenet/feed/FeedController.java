package com.pulsenet.feed;

import com.pulsenet.common.web.CursorPage;
import com.pulsenet.post.PostResponse;
import com.pulsenet.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Feeds")
public class FeedController {

  private final FeedService feeds;
  private final CurrentUser currentUser;

  public FeedController(FeedService feeds, CurrentUser currentUser) {
    this.feeds = feeds;
    this.currentUser = currentUser;
  }

  @Operation(summary = "Posts and reposts of followed accounts, newest first")
  @GetMapping("/feed/following")
  public CursorPage<PostResponse> following(
      @RequestParam(required = false) Long cursor,
      @RequestParam(defaultValue = "20") @Min(1) @Max(CursorPage.MAX_LIMIT) int limit) {
    return feeds.following(currentUser.id(), cursor, limit);
  }

  @Operation(summary = "Newest posts of accounts you do not follow yet")
  @GetMapping("/feed/discover")
  public CursorPage<PostResponse> discover(
      @RequestParam(required = false) Long cursor,
      @RequestParam(defaultValue = "20") @Min(1) @Max(CursorPage.MAX_LIMIT) int limit) {
    return feeds.discover(currentUser.idOrNull(), cursor, limit);
  }

  @Operation(summary = "Newest posts of everybody")
  @GetMapping("/feed/latest")
  public CursorPage<PostResponse> latest(
      @RequestParam(required = false) Long cursor,
      @RequestParam(defaultValue = "20") @Min(1) @Max(CursorPage.MAX_LIMIT) int limit) {
    return feeds.latest(currentUser.idOrNull(), cursor, limit);
  }

  @Operation(summary = "Posts of the last 7 days ranked by engagement and age")
  @GetMapping("/feed/trending")
  public CursorPage<PostResponse> trending(
      @RequestParam(required = false) Long cursor,
      @RequestParam(defaultValue = "20") @Min(1) @Max(CursorPage.MAX_LIMIT) int limit) {
    return feeds.trending(currentUser.idOrNull(), cursor, limit);
  }

  @Operation(summary = "Posts and reposts of one user, or their replies")
  @GetMapping("/users/{username}/posts")
  public CursorPage<PostResponse> author(
      @PathVariable String username,
      @RequestParam(defaultValue = "false") boolean replies,
      @RequestParam(required = false) Long cursor,
      @RequestParam(defaultValue = "20") @Min(1) @Max(CursorPage.MAX_LIMIT) int limit) {
    return feeds.author(username, replies, currentUser.idOrNull(), cursor, limit);
  }
}
