package com.pulsenet.interaction;

import com.pulsenet.interaction.InteractionRepository.Engagement;
import com.pulsenet.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/posts/{id:\\d+}")
@Tag(name = "Interactions")
public class InteractionController {

  private final InteractionService interactions;
  private final CurrentUser currentUser;

  public InteractionController(InteractionService interactions, CurrentUser currentUser) {
    this.interactions = interactions;
    this.currentUser = currentUser;
  }

  @Operation(summary = "Like a post (idempotent)")
  @PostMapping("/likes")
  public Engagement like(@PathVariable long id) {
    return interactions.like(currentUser.id(), id);
  }

  @Operation(summary = "Remove a like (idempotent)")
  @DeleteMapping("/likes")
  public Engagement unlike(@PathVariable long id) {
    return interactions.unlike(currentUser.id(), id);
  }

  @Operation(summary = "Repost to your followers (idempotent)")
  @PostMapping("/reposts")
  public Engagement repost(@PathVariable long id) {
    return interactions.repost(currentUser.id(), id);
  }

  @Operation(summary = "Undo a repost (idempotent)")
  @DeleteMapping("/reposts")
  public Engagement undoRepost(@PathVariable long id) {
    return interactions.undoRepost(currentUser.id(), id);
  }
}
