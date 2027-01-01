package com.pulsenet.interaction;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pulsenet.support.IntegrationTest;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

class InteractionApiIT extends IntegrationTest {

  /** Starts all tasks at the same moment. */
  private static void simultaneously(List<Callable<?>> tasks) throws InterruptedException {
    CountDownLatch start = new CountDownLatch(1);
    try (ExecutorService pool = Executors.newFixedThreadPool(tasks.size())) {
      tasks.forEach(task ->
          pool.submit(() -> {
            start.await();
            return task.call();
          }));
      start.countDown();
      pool.shutdown();
      assertThat(pool.awaitTermination(60, TimeUnit.SECONDS)).isTrue();
    }
  }

  @Test
  void likeAndUnlikeAreIdempotent() throws Exception {
    long id = createPost(register("author"), "like me");
    Account fan = register("fan");
    post("/posts/" + id + "/likes", fan).andExpect(jsonPath("$.likeCount").value(1));
    post("/posts/" + id + "/likes", fan)
        .andExpect(jsonPath("$.likeCount").value(1))
        .andExpect(jsonPath("$.liked").value(true));
    get("/posts/" + id, fan).andExpect(jsonPath("$.liked").value(true));
    get("/posts/" + id, null)
        .andExpect(jsonPath("$.liked").value(false))
        .andExpect(jsonPath("$.likeCount").value(1));
    delete("/posts/" + id + "/likes", fan).andExpect(jsonPath("$.likeCount").value(0));
    delete("/posts/" + id + "/likes", fan).andExpect(jsonPath("$.likeCount").value(0));
  }

  @Test
  void hammeringTheLikeButtonCountsOnce() throws Exception {
    long id = createPost(register("author"), "double click");
    Account fan = register("fan");
    List<Callable<?>> tasks = new ArrayList<>();
    for (int i = 0; i < 16; i++) {
      tasks.add(() -> post("/posts/" + id + "/likes", fan).andExpect(status().isOk()));
    }
    simultaneously(tasks);
    get("/posts/" + id, null).andExpect(jsonPath("$.likeCount").value(1));
    assertThat(count("SELECT count(*) FROM likes WHERE post_id = ?", id)).isEqualTo(1);
    assertThat(count("SELECT count(*) FROM notifications WHERE post_id = ?", id)).isEqualTo(1);
  }

  @Test
  void simultaneousLikesOfDifferentUsersLoseNoUpdate() throws Exception {
    long id = createPost(register("author"), "popular");
    List<Callable<?>> tasks = new ArrayList<>();
    for (int i = 0; i < 16; i++) {
      Account fan = register("fan");
      tasks.add(() -> post("/posts/" + id + "/likes", fan).andExpect(status().isOk()));
    }
    simultaneously(tasks);
    get("/posts/" + id, null).andExpect(jsonPath("$.likeCount").value(16));
  }

  @Test
  void mutualFollowsAtTheSameTimeDoNotDeadlock() throws Exception {
    for (int round = 0; round < 10; round++) {
      Account a = register("a");
      Account b = register("b");
      simultaneously(
          List.of(
              () -> post("/users/" + b.id() + "/follow", a).andExpect(status().isOk()),
              () -> post("/users/" + a.id() + "/follow", b).andExpect(status().isOk())));
      get("/users/" + a.username(), null)
          .andExpect(jsonPath("$.followerCount").value(1))
          .andExpect(jsonPath("$.followingCount").value(1));
    }
  }

  @Test
  void repostsReachFollowersAndCanBeUndone() throws Exception {
    Account author = register("author");
    Account sharer = register("sharer");
    Account reader = register("reader");
    follow(reader, sharer);
    long id = createPost(author, "spread the word");
    post("/posts/" + id + "/reposts", sharer).andExpect(jsonPath("$.repostCount").value(1));
    post("/posts/" + id + "/reposts", sharer).andExpect(jsonPath("$.repostCount").value(1));
    get("/feed/following", reader)
        .andExpect(jsonPath("$.items", hasSize(1)))
        .andExpect(jsonPath("$.items[0].repostedBy.username").value(sharer.username()));
    get("/users/" + sharer.username() + "/posts", null)
        .andExpect(jsonPath("$.items[*].id", contains((int) id)));
    delete("/posts/" + id + "/reposts", sharer).andExpect(jsonPath("$.repostCount").value(0));
    get("/feed/following", reader).andExpect(jsonPath("$.items", hasSize(0)));
  }

  @Test
  void bookmarksArePrivatePagedAndIdempotent() throws Exception {
    Account author = register("author");
    Account reader = register("reader");
    long first = createPost(author, "one");
    long second = createPost(author, "two");
    post("/bookmarks/" + second, reader).andExpect(status().isNoContent());
    post("/bookmarks/" + first, reader);
    post("/bookmarks/" + first, reader);
    var page = get("/bookmarks?limit=1", reader);
    page.andExpect(jsonPath("$.items[*].content", contains("one")))
        .andExpect(jsonPath("$.items[0].bookmarked").value(true));
    get("/bookmarks?limit=1&cursor=" + json(page, "$.nextCursor"), reader)
        .andExpect(jsonPath("$.items[*].content", contains("two")))
        .andExpect(jsonPath("$.nextCursor").doesNotExist());
    get("/bookmarks", author).andExpect(jsonPath("$.items", hasSize(0)));
    get("/bookmarks", null).andExpect(status().isUnauthorized());
    get("/posts/" + first, author).andExpect(jsonPath("$.bookmarked").value(false));
    delete("/posts/" + second, author);
    get("/bookmarks", reader).andExpect(jsonPath("$.items", hasSize(1)));
    delete("/bookmarks/" + first, reader).andExpect(status().isNoContent());
    get("/bookmarks", reader).andExpect(jsonPath("$.items", hasSize(0)));
  }
}
