package com.pulsenet.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.pulsenet.support.IntegrationTest;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;

class CacheIT extends IntegrationTest {

  @Autowired StringRedisTemplate redis;

  @Test
  void secondReadOfAProfileNeedsNoDatabase() {
    Account account = register("cached");
    get("/users/" + account.username(), null);
    assertThat(statements.during(() -> get("/users/" + account.username(), null))).isZero();
    String key = "pulsenet:v1:profiles:" + account.username();
    assertThat(redis.getExpire(key)).isBetween(1L, 300L);
  }

  @Test
  void secondReadOfAPostNeedsNoDatabaseAndWritesInvalidate() throws Exception {
    Account author = register("author");
    long id = createPost(author, "v1");
    get("/posts/" + id, null);
    assertThat(statements.during(() -> get("/posts/" + id, null))).isZero();
    put("/posts/" + id, author, "{\"content\": \"v2\"}");
    get("/posts/" + id, null).andExpect(jsonPath("$.content").value("v2"));
    post("/posts/" + id + "/likes", author);
    get("/posts/" + id, null).andExpect(jsonPath("$.likeCount").value(1));
  }

  @Test
  void cachedValuesContainNothingPrivate() {
    Account author = register("author");
    Account viewer = register("viewer");
    long id = createPost(author, "shared");
    post("/posts/" + id + "/likes", viewer);
    post("/bookmarks/" + id, viewer);
    get("/posts/" + id, viewer);
    get("/users/" + author.username(), viewer);
    String post = redis.opsForValue().get("pulsenet:v1:posts:" + id);
    String profile = redis.opsForValue().get("pulsenet:v1:profiles:" + author.username());
    assertThat(post).contains("shared").doesNotContain("bookmarked", "liked", viewer.username());
    assertThat(profile).doesNotContain("@test.local", "following\"", "blocked", "@class");
  }

  /** Regression: asynchronous cache writes used to bring evicted profiles back now and then. */
  @Test
  void evictionIsNeverOvertakenByAnEarlierPut() throws Exception {
    Account account = register("race");
    for (int i = 0; i < 100; i++) {
      put("/users/me", account, "{\"displayName\": \"Name %d\"}".formatted(i))
          .andExpect(jsonPath("$.displayName").value("Name " + i));
    }
  }

  @Test
  void missesAreNotCached() {
    get("/users/not_yet_there", null);
    Set<String> keys = redis.keys("pulsenet:v1:profiles:not_yet_there");
    assertThat(keys).isEmpty();
  }
}
