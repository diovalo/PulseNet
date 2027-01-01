package com.pulsenet.bookmark;

import com.pulsenet.common.web.CursorPage;
import com.pulsenet.post.PostResponse;
import com.pulsenet.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/bookmarks")
@Tag(name = "Bookmarks")
public class BookmarkController {

  private final BookmarkService bookmarks;
  private final CurrentUser currentUser;

  public BookmarkController(BookmarkService bookmarks, CurrentUser currentUser) {
    this.bookmarks = bookmarks;
    this.currentUser = currentUser;
  }

  @Operation(summary = "Own bookmarks, most recently saved first")
  @GetMapping
  public CursorPage<PostResponse> list(
      @RequestParam(required = false) Long cursor,
      @RequestParam(defaultValue = "20") @Min(1) @Max(CursorPage.MAX_LIMIT) int limit) {
    return bookmarks.list(currentUser.id(), cursor, limit);
  }

  @Operation(summary = "Save a post (idempotent)")
  @PostMapping("/{postId}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void add(@PathVariable long postId) {
    bookmarks.add(currentUser.id(), postId);
  }

  @Operation(summary = "Remove a saved post (idempotent)")
  @DeleteMapping("/{postId}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void remove(@PathVariable long postId) {
    bookmarks.remove(currentUser.id(), postId);
  }
}
