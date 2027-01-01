package com.pulsenet.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pulsenet.interaction.InteractionService;
import com.pulsenet.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.transaction.support.TransactionTemplate;

class NotificationApiIT extends IntegrationTest {

  @Autowired InteractionService interactions;
  @Autowired TransactionTemplate transaction;

  @Test
  void everyKindOfActivityNotifiesTheRightPerson() throws Exception {
    Account me = register("me");
    Account other = register("other");
    long id = createPost(me, "hello");
    follow(other, me);
    post("/posts/" + id + "/likes", other);
    reply(other, id, "hi");
    post("/posts/" + id + "/reposts", other);
    post("/posts", other, "{\"content\": \"q\", \"quoteOfId\": %d}".formatted(id));
    createPost(other, "thanks @" + me.username());
    get("/notifications", me)
        .andExpect(
            jsonPath(
                "$.items[*].type",
                contains("MENTION", "QUOTE", "REPOST", "REPLY", "LIKE", "FOLLOW")))
        .andExpect(jsonPath("$.items[4].postExcerpt").value("hello"))
        .andExpect(jsonPath("$.items[5].actor.username").value(other.username()));
    get("/notifications", other).andExpect(jsonPath("$.items", hasSize(0)));
  }

  @Test
  void ownActivityAndRepeatedLikesStaySilent() throws Exception {
    Account me = register("me");
    Account fan = register("fan");
    long id = createPost(me, "talking to myself @" + me.username());
    post("/posts/" + id + "/likes", me);
    reply(me, id, "me again");
    get("/notifications/unread-count", me).andExpect(jsonPath("$.count").value(0));
    for (int i = 0; i < 3; i++) {
      post("/posts/" + id + "/likes", fan);
      delete("/posts/" + id + "/likes", fan);
    }
    get("/notifications/unread-count", me).andExpect(jsonPath("$.count").value(1));
  }

  @Test
  void readStateBelongsToTheRecipient() throws Exception {
    Account me = register("me");
    Account fan = register("fan");
    long id = createPost(me, "x");
    post("/posts/" + id + "/likes", fan);
    follow(fan, me);
    int first = json(get("/notifications", me), "$.items[0].id");
    call(HttpMethod.PATCH, "/notifications/" + first + "/read", fan, null)
        .andExpect(status().isNotFound());
    get("/notifications/unread-count", me).andExpect(jsonPath("$.count").value(2));
    call(HttpMethod.PATCH, "/notifications/" + first + "/read", me, null)
        .andExpect(status().isNoContent());
    get("/notifications/unread-count", me).andExpect(jsonPath("$.count").value(1));
    post("/notifications/read-all", me).andExpect(status().isNoContent());
    get("/notifications/unread-count", me).andExpect(jsonPath("$.count").value(0));
    get("/notifications?limit=1", me).andExpect(jsonPath("$.nextCursor").value("" + first));
  }

  @Test
  void switchedOffTypesAreNotStored() throws Exception {
    Account me = register("me");
    Account fan = register("fan");
    get("/notifications/preferences", me).andExpect(jsonPath("$.likes").value(true));
    put(
            "/notifications/preferences",
            me,
            """
            {"follows": true, "likes": false, "replies": true, "reposts": true, "mentions": true}
            """)
        .andExpect(jsonPath("$.likes").value(false));
    long id = createPost(me, "x");
    post("/posts/" + id + "/likes", fan);
    reply(fan, id, "but replies arrive");
    get("/notifications", me).andExpect(jsonPath("$.items[*].type", contains("REPLY")));
  }

  @Test
  void deletedPostTakesItsNotificationsAlong() throws Exception {
    Account me = register("me");
    Account fan = register("fan");
    long id = createPost(me, "x");
    post("/posts/" + id + "/likes", fan);
    delete("/posts/" + id, me);
    get("/notifications", me).andExpect(jsonPath("$.items", hasSize(0)));
  }

  @Test
  void editingAPostNotifiesOnlyNewlyMentionedPeople() throws Exception {
    Account me = register("me");
    Account a = register("a_name");
    Account b = register("b_name");
    long id = createPost(me, "hi @" + a.username());
    put(
        "/posts/" + id,
        me,
        "{\"content\": \"hi @%s and @%s\"}".formatted(a.username(), b.username()));
    get("/notifications/unread-count", a).andExpect(jsonPath("$.count").value(1));
    get("/notifications/unread-count", b).andExpect(jsonPath("$.count").value(1));
  }

  @Test
  void rolledBackActionLeavesNeitherCountNorNotification() {
    Account me = register("me");
    Account fan = register("fan");
    long id = createPost(me, "x");
    assertThatThrownBy(() ->
            transaction.executeWithoutResult(status -> {
              interactions.like(fan.id(), id);
              throw new IllegalStateException("crash before the commit");
            }))
        .isInstanceOf(IllegalStateException.class);
    assertThat(count("SELECT count(*) FROM likes WHERE post_id = ?", id)).isZero();
    assertThat(count("SELECT like_count FROM posts WHERE id = ?", id)).isZero();
    assertThat(count("SELECT count(*) FROM notifications WHERE post_id = ?", id)).isZero();
  }
}
