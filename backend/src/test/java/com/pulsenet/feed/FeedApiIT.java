package com.pulsenet.feed;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pulsenet.support.IntegrationTest;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.junit.jupiter.api.Test;

class FeedApiIT extends IntegrationTest {

  @Test
  void followingFeedContainsOwnAndFollowedPostsNewestFirst() throws Exception {
    Account me = register("me");
    Account friend = register("friend");
    Account stranger = register("stranger");
    follow(me, friend);
    createPost(friend, "friend 1");
    createPost(stranger, "stranger");
    createPost(me, "mine");
    long last = createPost(friend, "friend 2");
    reply(friend, last, "replies stay out of the feed");
    get("/feed/following", me)
        .andExpect(jsonPath("$.items[*].content", contains("friend 2", "mine", "friend 1")));
    get("/feed/following", null).andExpect(status().isUnauthorized());
  }

  @Test
  void cursorWalksThroughEverythingWithoutGapsOrRepeatsWhileNewPostsArrive() {
    Account me = register("me");
    Account friend = register("friend");
    follow(me, friend);
    List<Integer> expected = new ArrayList<>();
    for (int i = 0; i < 11; i++) {
      expected.addFirst((int) createPost(friend, "post " + i));
    }
    List<Integer> seen = new ArrayList<>();
    String cursor = "";
    do {
      var page = get("/feed/following?limit=3&cursor=" + cursor, me);
      seen.addAll(json(page, "$.items[*].id"));
      cursor = json(page, "$.nextCursor");
      createPost(friend, "arrives while scrolling");
    } while (cursor != null);
    assertThat(seen)
        .containsExactlyElementsOf(expected)
        .isSortedAccordingTo(Comparator.reverseOrder());
  }

  @Test
  void discoverLeavesOutFollowedAndOwnPostsButLatestDoesNot() {
    Account me = register("me");
    Account friend = register("friend");
    Account stranger = register("stranger");
    follow(me, friend);
    int own = (int) createPost(me, "own");
    int followed = (int) createPost(friend, "followed");
    int foreign = (int) createPost(stranger, "foreign");
    List<Integer> discover = json(get("/feed/discover?limit=50", me), "$.items[*].id");
    assertThat(discover).contains(foreign).doesNotContain(own, followed);
    List<Integer> latest = json(get("/feed/latest?limit=50", me), "$.items[*].id");
    assertThat(latest).containsSubsequence(foreign, followed, own);
    List<Integer> anonymous = json(get("/feed/discover?limit=50", null), "$.items[*].id");
    assertThat(anonymous).contains(own, followed, foreign);
  }

  @Test
  void trendingRanksEngagementAndIsServedFromOneSnapshot() throws Exception {
    Account author = register("author");
    createPost(author, "quiet");
    long loud = createPost(author, "loud");
    for (int i = 0; i < 6; i++) {
      reply(register("fan"), loud, "wow");
    }
    clearCaches();
    get("/feed/trending?limit=1", null).andExpect(jsonPath("$.items[0].id").value((int) loud));
    Account blocker = register("blocker");
    post("/users/" + author.id() + "/block", blocker);
    List<Integer> filtered = json(get("/feed/trending?limit=50", blocker), "$.items[*].id");
    assertThat(filtered).doesNotContain((int) loud);
  }

  @Test
  void repostsOfHiddenAuthorsDisappearWithoutEndingTheFeed() throws Exception {
    Account me = register("me");
    Account friend = register("friend");
    Account hidden = register("hidden");
    follow(me, friend);
    long oldest = createPost(friend, "oldest");
    long secret = createPost(hidden, "hidden");
    post("/posts/" + secret + "/reposts", friend);
    post("/users/" + hidden.id() + "/block", me);
    var page = get("/feed/following?limit=1", me);
    page.andExpect(jsonPath("$.items", hasSize(0)));
    get("/feed/following?limit=1&cursor=" + json(page, "$.nextCursor"), me)
        .andExpect(jsonPath("$.items[*].id", contains((int) oldest)));
  }

  @Test
  void repliesTabShowsOnlyReplies() throws Exception {
    Account author = register("author");
    long id = createPost(author, "post");
    reply(author, id, "reply");
    get("/users/" + author.username() + "/posts?replies=true", null)
        .andExpect(jsonPath("$.items[*].content", contains("reply")));
    get("/users/" + author.username() + "/posts", null)
        .andExpect(jsonPath("$.items[*].content", contains("post")));
  }

  @Test
  void limitsAreEnforced() throws Exception {
    for (String query : List.of("limit=0", "limit=51", "limit=x", "cursor=abc")) {
      get("/feed/latest?" + query, null)
          .andExpect(status().isBadRequest())
          .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }
    get("/feed/latest?cursor=1", null).andExpect(jsonPath("$.items", hasSize(0)));
  }
}
