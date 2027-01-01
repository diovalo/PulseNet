package com.pulsenet.feed;

import static org.assertj.core.api.Assertions.assertThat;

import com.pulsenet.post.Post;
import com.pulsenet.post.PostRepository;
import com.pulsenet.profile.ProfileRepository;
import com.pulsenet.support.IntegrationTest;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

/** Guards against N+1 regressions and records the comparison with a naive implementation. */
class QueryCountIT extends IntegrationTest {

  @Autowired FeedService feeds;
  @Autowired PostRepository posts;
  @Autowired ProfileRepository profiles;
  @Autowired TransactionTemplate transaction;

  /** What a straightforward "load entities, then touch their associations" loop would do. */
  private List<String> naiveFeed(List<Long> ids, long viewer) {
    return transaction.execute(status -> {
      List<String> result = new ArrayList<>();
      for (Post post : posts.findAllById(ids)) {
        String line = post.getAuthor().getUsername(); // lazy proxy: one SELECT per author
        line += profiles.findById(post.getAuthor().getId()).orElseThrow().getDisplayName();
        line +=
            jdbc.queryForList("SELECT media_id FROM post_media WHERE post_id = ?", post.getId());
        line +=
            jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM likes WHERE user_id = ? AND post_id = ?)",
                Boolean.class,
                viewer,
                post.getId());
        result.add(line);
      }
      return result;
    });
  }

  @Test
  void feedPageNeedsAConstantNumberOfStatements() throws Exception {
    Account me = register("me");
    List<Long> ids = new ArrayList<>();
    for (int i = 0; i < 20; i++) {
      Account author = register("author");
      follow(me, author);
      ids.add(createPost(author, "post " + i));
    }
    int small = statements.during(() -> feeds.following(me.id(), null, 5));
    int large = statements.during(() -> feeds.following(me.id(), null, 20));
    int naive = statements.during(() -> naiveFeed(ids, me.id()));

    assertThat(large).isEqualTo(small).isLessThanOrEqualTo(4);
    assertThat(naive).isGreaterThan(60);
    Files.writeString(
        Path.of("target", "query-count.json"),
        "{\"pageSize\": 20, \"naiveStatements\": %d, \"batchedStatements\": %d}%n"
            .formatted(naive, large));
  }
}
