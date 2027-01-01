package com.pulsenet.search;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pulsenet.support.IntegrationTest;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;

class SearchApiIT extends IntegrationTest {

  @Test
  void findsUsersByNameExactMatchFirst() throws Exception {
    Account exact = register("zebra");
    Account other = register("the_zebra");
    get("/search/users?q=" + exact.username(), null)
        .andExpect(jsonPath("$.items[0].username").value(exact.username()));
    List<String> found = json(get("/search/users?q=@ZEBRA", null), "$.items[*].username");
    assertThat(found).contains(exact.username(), other.username());
    put("/users/me", other, "{\"displayName\": \"Quetzal Bird\"}");
    get("/search/users?q=quetzal", null)
        .andExpect(jsonPath("$.items[*].username", contains(other.username())));
  }

  @Test
  void wildcardsInTheQueryAreLiteral() throws Exception {
    register("someone");
    get("/search/users?q=%25%25%25", null).andExpect(jsonPath("$.items", hasSize(0)));
  }

  @Test
  void rankedUsersArePagedByOffset() {
    for (int i = 0; i < 3; i++) {
      register("paged_walrus");
    }
    var first = get("/search/users?q=paged_walrus&limit=2", null);
    List<String> all = new java.util.ArrayList<>(json(first, "$.items[*].username"));
    var second =
        get("/search/users?q=paged_walrus&limit=2&cursor=" + json(first, "$.nextCursor"), null);
    all.addAll(json(second, "$.items[*].username"));
    assertThat(all).hasSize(3).doesNotHaveDuplicates();
    assertThat(IntegrationTest.<String>json(second, "$.nextCursor")).isNull();
  }

  @Test
  void fullTextSearchSupportsPhrasesAndExclusion() throws Exception {
    Account author = register("author");
    createPost(author, "xylophone lessons for beginners");
    createPost(author, "lessons about a xylophone");
    get("/search/posts?q=xylophone", null)
        .andExpect(jsonPath("$.items", hasSize(2)))
        .andExpect(jsonPath("$.items[0].content").value("lessons about a xylophone"));
    get("/search/posts?q=\"xylophone lessons\"", null).andExpect(jsonPath("$.items", hasSize(1)));
    get("/search/posts?q=xylophone -beginners", null).andExpect(jsonPath("$.items", hasSize(1)));
    get("/search/posts?q='); DROP TABLE posts;--", null)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.items", hasSize(0)));
  }

  @Test
  void hashtagsFollowEditsAndDeletions() throws Exception {
    Account author = register("author");
    long id = createPost(author, "about #narwhals");
    get("/search/hashtags?q=%23Narw", null)
        .andExpect(jsonPath("$.items[0].tag").value("narwhals"))
        .andExpect(jsonPath("$.items[0].postCount").value(1));
    get("/hashtags/narwhals/posts", null).andExpect(jsonPath("$.items[*].id", contains((int) id)));
    put("/posts/" + id, author, "{\"content\": \"about #beluga\"}");
    get("/hashtags/narwhals/posts", null).andExpect(jsonPath("$.items", hasSize(0)));
    get("/hashtags/beluga/posts", null).andExpect(jsonPath("$.items", hasSize(1)));
    delete("/posts/" + id, author);
    get("/search/hashtags?q=beluga", null).andExpect(jsonPath("$.items", hasSize(0)));
  }

  @Test
  void trendingTagsCountPeopleNotPosts() {
    Account spammer = register("spammer");
    for (int i = 0; i < 5; i++) {
      createPost(spammer, "buy now #spamtag");
    }
    for (int i = 0; i < 2; i++) {
      createPost(register("fan"), "love it #lovedtag");
    }
    clearCaches();
    List<String> tags = json(get("/hashtags/trending?limit=20", null), "$[*].tag");
    assertThat(tags).containsSubsequence("lovedtag", "spamtag");
  }

  @Test
  void recentSearchesArePrivateLimitedAndRemovable() throws Exception {
    Account me = register("me");
    for (int i = 0; i < 12; i++) {
      post("/search/recent", me, "{\"query\": \"term %d\"}".formatted(i));
    }
    post("/search/recent", me, "{\"query\": \"term 5\"}")
        .andExpect(jsonPath("$", hasSize(10)))
        .andExpect(jsonPath("$[0]").value("term 5"));
    get("/search/recent", register("other")).andExpect(jsonPath("$", hasSize(0)));
    call(HttpMethod.DELETE, "/search/recent?q=term 5", me, null).andExpect(status().isNoContent());
    get("/search/recent", me).andExpect(jsonPath("$", hasSize(9)));
    delete("/search/recent", me);
    get("/search/recent", me).andExpect(jsonPath("$", hasSize(0)));
    get("/search/recent", null).andExpect(status().isUnauthorized());
    get("/search/posts?q=", me).andExpect(status().isBadRequest());
  }
}
