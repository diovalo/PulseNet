package com.pulsenet.post;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class PostResponseTest {

  private static PostCore core(long id, long authorId, PostCore quote, boolean deleted) {
    return new PostCore(
        id,
        new PostCore.Author(authorId, "user" + authorId, "User", null),
        "secret text",
        null,
        null,
        null,
        quote == null ? null : quote.id(),
        quote,
        List.of(),
        1,
        2,
        3,
        4,
        Instant.EPOCH,
        null,
        deleted);
  }

  @Test
  void deletedPostRevealsNeitherAuthorNorContent() {
    PostResponse response = PostResponse.of(core(1, 10, null, true), ViewerState.ANONYMOUS, null);
    assertThat(response.deleted()).isTrue();
    assertThat(response.author()).isNull();
    assertThat(response.content()).isEmpty();
    assertThat(response.replyCount()).isEqualTo(2);
  }

  @Test
  void postOfHiddenAuthorLooksLikeADeletedOne() {
    ViewerState viewer = new ViewerState(Set.of(), Set.of(), Set.of(), Set.of(10L));
    PostResponse response = PostResponse.of(core(1, 10, null, false), viewer, null);
    assertThat(response.author()).isNull();
    assertThat(response.content()).isEmpty();
  }

  @Test
  void quoteOfHiddenAuthorIsMarkedUnavailable() {
    ViewerState viewer = new ViewerState(Set.of(), Set.of(), Set.of(), Set.of(20L));
    PostResponse response =
        PostResponse.of(core(1, 10, core(2, 20, null, false), false), viewer, null);
    assertThat(response.content()).isEqualTo("secret text");
    assertThat(response.quote().available()).isFalse();
    assertThat(response.quote().content()).isEmpty();
    assertThat(response.quote().author()).isNull();
  }

  @Test
  void viewerFlagsComeFromTheViewerStateOnly() {
    ViewerState viewer = new ViewerState(Set.of(1L), Set.of(), Set.of(1L), Set.of());
    PostResponse response = PostResponse.of(core(1, 10, null, false), viewer, null);
    assertThat(response.liked()).isTrue();
    assertThat(response.reposted()).isFalse();
    assertThat(response.bookmarked()).isTrue();
  }
}
