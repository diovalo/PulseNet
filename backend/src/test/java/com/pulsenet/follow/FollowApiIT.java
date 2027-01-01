package com.pulsenet.follow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pulsenet.support.IntegrationTest;
import java.util.List;
import org.junit.jupiter.api.Test;

class FollowApiIT extends IntegrationTest {

  @Test
  void followingTwiceCountsOnce() throws Exception {
    Account a = register("a");
    Account b = register("b");
    post("/users/" + b.id() + "/follow", a)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.following").value(true));
    follow(a, b);
    get("/users/" + b.username(), a)
        .andExpect(jsonPath("$.followerCount").value(1))
        .andExpect(jsonPath("$.viewer.following").value(true));
    get("/users/" + a.username(), b)
        .andExpect(jsonPath("$.followingCount").value(1))
        .andExpect(jsonPath("$.viewer.followsYou").value(true));
    delete("/users/" + b.id() + "/follow", a).andExpect(jsonPath("$.following").value(false));
    delete("/users/" + b.id() + "/follow", a);
    get("/users/" + b.username(), a).andExpect(jsonPath("$.followerCount").value(0));
  }

  @Test
  void followRules() throws Exception {
    Account a = register("a");
    post("/users/" + a.id() + "/follow", a)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("SELF_REFERENCE"));
    post("/users/999999999/follow", a).andExpect(status().isNotFound());
    post("/users/" + a.id() + "/follow", null).andExpect(status().isUnauthorized());
  }

  @Test
  void listsArePagedNewestFirst() throws Exception {
    Account star = register("star");
    Account first = register("first");
    Account second = register("second");
    Account third = register("third");
    List.of(first, second, third).forEach(fan -> follow(fan, star));
    var page = get("/users/" + star.username() + "/followers?limit=2", null);
    page.andExpect(jsonPath("$.items[*].username", contains(third.username(), second.username())));
    String cursor = json(page, "$.nextCursor");
    get("/users/" + star.username() + "/followers?limit=2&cursor=" + cursor, first)
        .andExpect(jsonPath("$.items[*].username", contains(first.username())))
        .andExpect(jsonPath("$.items[0].isMe").value(true))
        .andExpect(jsonPath("$.nextCursor").doesNotExist());
    get("/users/" + first.username() + "/following", null)
        .andExpect(jsonPath("$.items[*].username", contains(star.username())));
  }

  @Test
  void blockingSeparatesTwoAccountsCompletely() throws Exception {
    Account a = register("a");
    Account b = register("b");
    follow(a, b);
    follow(b, a);
    long post = createPost(b, "visible until blocked");
    post("/users/" + b.id() + "/block", a).andExpect(jsonPath("$.blocked").value(true));

    assertThat(count("SELECT count(*) FROM follows WHERE follower_id IN (?, ?)", a.id(), b.id()))
        .isZero();
    get("/users/" + a.username(), b).andExpect(status().isNotFound());
    get("/users/" + b.username(), a)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.viewer.blocked").value(true))
        .andExpect(jsonPath("$.followerCount").value(0));
    get("/posts/" + post, a).andExpect(status().isNotFound());
    get("/posts/" + post, null).andExpect(status().isOk());
    post("/posts/" + post + "/likes", a).andExpect(status().isNotFound());
    post("/users/" + a.id() + "/follow", b).andExpect(status().isForbidden());
    get("/users/me/blocks", a).andExpect(jsonPath("$[*].username", contains(b.username())));
    get("/notifications", a).andExpect(jsonPath("$.items", hasSize(0)));

    delete("/users/" + b.id() + "/block", a).andExpect(jsonPath("$.blocked").value(false));
    get("/posts/" + post, a).andExpect(status().isOk());
  }

  @Test
  void suggestionsPreferFriendsOfFriends() throws Exception {
    Account me = register("me");
    Account friend = register("friend");
    Account candidate = register("candidate");
    follow(me, friend);
    follow(friend, candidate);
    get("/users/suggestions?limit=5", me)
        .andExpect(jsonPath("$[0].username").value(candidate.username()));
    follow(me, candidate);
    List<String> names = json(get("/users/suggestions?limit=20", me), "$[*].username");
    assertThat(names).doesNotContain(me.username(), friend.username(), candidate.username());
  }
}
