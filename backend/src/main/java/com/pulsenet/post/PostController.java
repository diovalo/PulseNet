package com.pulsenet.post;

import com.pulsenet.common.web.CursorPage;
import com.pulsenet.post.PostDtos.CreatePostRequest;
import com.pulsenet.post.PostDtos.CreateReplyRequest;
import com.pulsenet.post.PostDtos.EditPostRequest;
import com.pulsenet.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.net.URI;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/posts")
@Tag(name = "Posts")
public class PostController {

  private final PostService posts;
  private final CurrentUser currentUser;

  public PostController(PostService posts, CurrentUser currentUser) {
    this.posts = posts;
    this.currentUser = currentUser;
  }

  @Operation(summary = "Create a post or quote post")
  @PostMapping
  public ResponseEntity<PostResponse> create(@Valid @RequestBody CreatePostRequest body) {
    return created(posts.create(currentUser.id(), body));
  }

  @Operation(summary = "One post")
  @GetMapping("/{id:\\d+}")
  public PostResponse get(@PathVariable long id) {
    return posts.get(id, currentUser.idOrNull());
  }

  @Operation(summary = "Edit the text of an own post")
  @PutMapping("/{id:\\d+}")
  public PostResponse edit(@PathVariable long id, @Valid @RequestBody EditPostRequest body) {
    return posts.edit(currentUser.id(), id, body.content());
  }

  @Operation(summary = "Delete an own post or reply")
  @DeleteMapping("/{id:\\d+}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void delete(@PathVariable long id) {
    posts.delete(currentUser.id(), id);
  }

  @Operation(summary = "Direct replies, oldest first")
  @GetMapping("/{id:\\d+}/replies")
  public CursorPage<PostResponse> replies(
      @PathVariable long id,
      @RequestParam(required = false) Long cursor,
      @RequestParam(defaultValue = "20") @Min(1) @Max(CursorPage.MAX_LIMIT) int limit) {
    return posts.replies(id, currentUser.idOrNull(), cursor, limit);
  }

  @Operation(summary = "Posts above this one in its conversation, oldest first")
  @GetMapping("/{id:\\d+}/thread")
  public List<PostResponse> thread(@PathVariable long id) {
    return posts.ancestors(id, currentUser.idOrNull());
  }

  @Operation(summary = "Reply to a post")
  @PostMapping("/{id:\\d+}/replies")
  public ResponseEntity<PostResponse> reply(
      @PathVariable long id, @Valid @RequestBody CreateReplyRequest body) {
    return created(posts.reply(currentUser.id(), id, body));
  }

  private static ResponseEntity<PostResponse> created(PostResponse post) {
    return ResponseEntity.created(URI.create("/api/v1/posts/" + post.id())).body(post);
  }
}
