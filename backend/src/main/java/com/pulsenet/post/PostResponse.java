package com.pulsenet.post;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;

public record PostResponse(
    long id,
    @Schema(nullable = true, description = "Null for a deleted post") PostCore.Author author,
    String content,
    Long parentId,
    Long rootId,
    String replyToUsername,
    @Schema(nullable = true) Quote quote,
    List<PostCore.Media> media,
    int likeCount,
    int replyCount,
    int repostCount,
    int quoteCount,
    Instant createdAt,
    Instant editedAt,
    boolean deleted,
    boolean liked,
    boolean reposted,
    boolean bookmarked,
    @Schema(nullable = true, description = "Set in feeds when the entry is a repost")
        PostCore.Author repostedBy) {

  /** A quoted post; {@code available} is false when it was deleted or is hidden from the viewer. */
  public record Quote(
      long id,
      boolean available,
      PostCore.Author author,
      String content,
      List<PostCore.Media> media,
      Instant createdAt) {

    static Quote of(PostCore core, ViewerState viewer) {
      if (core == null) {
        return null;
      }
      if (core.deleted() || viewer.hiddenAuthors().contains(core.author().id())) {
        return new Quote(core.id(), false, null, "", List.of(), core.createdAt());
      }
      return new Quote(
          core.id(), true, core.author(), core.content(), core.media(), core.createdAt());
    }
  }

  static PostResponse of(PostCore core, ViewerState viewer, PostCore.Author repostedBy) {
    // A blocked author can still appear as an ancestor in a thread; render it like a tombstone.
    boolean hidden = core.deleted() || viewer.hiddenAuthors().contains(core.author().id());
    return new PostResponse(
        core.id(),
        hidden ? null : core.author(),
        hidden ? "" : core.content(),
        core.parentId(),
        core.rootId(),
        core.replyToUsername(),
        hidden ? null : Quote.of(core.quote(), viewer),
        hidden ? List.of() : core.media(),
        core.likeCount(),
        core.replyCount(),
        core.repostCount(),
        core.quoteCount(),
        core.createdAt(),
        core.editedAt(),
        hidden,
        viewer.liked().contains(core.id()),
        viewer.reposted().contains(core.id()),
        viewer.bookmarked().contains(core.id()),
        repostedBy);
  }
}
