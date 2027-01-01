package com.pulsenet.search;

import com.pulsenet.common.web.CursorPage;
import com.pulsenet.post.PostResponse;
import com.pulsenet.profile.UserSummary;
import com.pulsenet.search.TrendingTags.TagCount;
import com.pulsenet.search.TrendingTags.TrendingTag;
import com.pulsenet.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Search")
public class SearchController {

  private static final int MAX_QUERY = 80;

  private final SearchService search;
  private final CurrentUser currentUser;

  public SearchController(SearchService search, CurrentUser currentUser) {
    this.search = search;
    this.currentUser = currentUser;
  }

  @Operation(summary = "Find users by user name or display name")
  @GetMapping("/search/users")
  public CursorPage<UserSummary> users(
      @RequestParam @NotBlank @Size(max = MAX_QUERY) String q,
      @RequestParam(required = false) Long cursor,
      @RequestParam(defaultValue = "20") @Min(1) @Max(CursorPage.MAX_LIMIT) int limit) {
    return search.users(q, currentUser.idOrNull(), cursor, limit);
  }

  @Operation(summary = "Full-text search; supports \"phrases\", OR and -exclusion")
  @GetMapping("/search/posts")
  public CursorPage<PostResponse> posts(
      @RequestParam @NotBlank @Size(max = MAX_QUERY) String q,
      @RequestParam(required = false) Long cursor,
      @RequestParam(defaultValue = "20") @Min(1) @Max(CursorPage.MAX_LIMIT) int limit) {
    return search.posts(q, currentUser.idOrNull(), cursor, limit);
  }

  @Operation(summary = "Hashtags starting with the query")
  @GetMapping("/search/hashtags")
  public CursorPage<TagCount> hashtags(
      @RequestParam @NotBlank @Size(max = MAX_QUERY) String q,
      @RequestParam(required = false) Long cursor,
      @RequestParam(defaultValue = "20") @Min(1) @Max(CursorPage.MAX_LIMIT) int limit) {
    return search.hashtags(q, cursor, limit);
  }

  @Operation(summary = "Own recent searches, newest first")
  @GetMapping("/search/recent")
  public List<String> recent() {
    return search.recent(currentUser.id());
  }

  @Operation(summary = "Remember a submitted search")
  @PostMapping("/search/recent")
  public List<String> remember(@Valid @RequestBody RememberRequest body) {
    return search.remember(currentUser.id(), body.query());
  }

  @Operation(summary = "Forget one recent search, or all of them")
  @DeleteMapping("/search/recent")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void forget(@RequestParam(required = false) String q) {
    search.forget(currentUser.id(), q);
  }

  @Operation(summary = "Hashtags used by the most authors in the last 7 days")
  @GetMapping("/hashtags/trending")
  public List<TrendingTag> trending(@RequestParam(defaultValue = "8") @Min(1) @Max(20) int limit) {
    return search.trendingHashtags(limit);
  }

  @Operation(summary = "Posts with a hashtag, newest first")
  @GetMapping("/hashtags/{tag}/posts")
  public CursorPage<PostResponse> byHashtag(
      @PathVariable @Size(max = 51) String tag,
      @RequestParam(required = false) Long cursor,
      @RequestParam(defaultValue = "20") @Min(1) @Max(CursorPage.MAX_LIMIT) int limit) {
    return search.postsByHashtag(tag, currentUser.idOrNull(), cursor, limit);
  }

  public record RememberRequest(@NotBlank @Size(max = MAX_QUERY) String query) {}
}
