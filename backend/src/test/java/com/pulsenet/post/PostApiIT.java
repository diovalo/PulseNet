package com.pulsenet.post;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pulsenet.support.IntegrationTest;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.OptimisticLockingFailureException;

class PostApiIT extends IntegrationTest {

  @Autowired PostRepository posts;

  @Test
  void lifeCycleOfAPost() throws Exception {
    Account author = register("author");
    long id = createPost(author, "First #Hello");
    get("/posts/" + id, null)
        .andExpect(jsonPath("$.content").value("First #Hello"))
        .andExpect(jsonPath("$.author.username").value(author.username()))
        .andExpect(jsonPath("$.editedAt").doesNotExist());
    put("/posts/" + id, author, "{\"content\": \"Second #World\"}")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.editedAt").exists());
    get("/posts/" + id, null).andExpect(jsonPath("$.content").value("Second #World"));
    get("/users/" + author.username(), null).andExpect(jsonPath("$.postCount").value(1));

    delete("/posts/" + id, author).andExpect(status().isNoContent());
    get("/posts/" + id, null).andExpect(status().isNotFound());
    delete("/posts/" + id, author).andExpect(status().isNotFound());
    put("/posts/" + id, author, "{\"content\": \"x\"}").andExpect(status().isNotFound());
    get("/users/" + author.username(), null).andExpect(jsonPath("$.postCount").value(0));
  }

  @Test
  void strangersCanNeitherEditNorDelete() throws Exception {
    long id = createPost(register("author"), "mine");
    Account other = register("other");
    put("/posts/" + id, other, "{\"content\": \"stolen\"}")
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    delete("/posts/" + id, other).andExpect(status().isForbidden());
    post("/posts", null, "{\"content\": \"anonymous\"}").andExpect(status().isUnauthorized());
    get("/posts/" + id, null).andExpect(jsonPath("$.content").value("mine"));
  }

  @Test
  void contentRules() throws Exception {
    Account author = register("author");
    post("/posts", author, "{\"content\": \"   \"}")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("EMPTY_POST"));
    post("/posts", author, "{\"content\": \"%s\"}".formatted("x".repeat(501)))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errors.content").exists());
    post("/posts", author, "{\"content\": \"%s\"}".formatted("ä".repeat(500)))
        .andExpect(status().isCreated());
    post("/posts", author, "{\"content\": \"q\", \"quoteOfId\": 999999999}")
        .andExpect(status().isNotFound());
  }

  @Test
  void threadsShowAncestorsAndDirectReplies() throws Exception {
    Account a = register("a");
    Account b = register("b");
    long root = createPost(a, "root");
    long first = reply(b, root, "first");
    long nested = reply(a, first, "nested");
    reply(b, root, "second");

    get("/posts/" + root + "/replies", null)
        .andExpect(jsonPath("$.items[*].content", contains("first", "second")))
        .andExpect(jsonPath("$.items[0].replyToUsername").value(a.username()))
        .andExpect(jsonPath("$.items[0].replyCount").value(1));
    get("/posts/" + nested + "/thread", null)
        .andExpect(jsonPath("$[*].content", contains("root", "first")));
    get("/posts/" + nested, null).andExpect(jsonPath("$.rootId").value((int) root));
    get("/posts/" + root, null).andExpect(jsonPath("$.replyCount").value(2));
    String cursor = json(get("/posts/" + root + "/replies?limit=1", null), "$.nextCursor");
    get("/posts/" + root + "/replies?limit=1&cursor=" + cursor, null)
        .andExpect(jsonPath("$.items[*].content", contains("second")));
  }

  @Test
  void deletedReplyBecomesATombstoneOnlyWhileItHasAnswers() throws Exception {
    Account a = register("a");
    long root = createPost(a, "root");
    long middle = reply(a, root, "middle");
    long leaf = reply(a, middle, "leaf");
    delete("/posts/" + middle, a).andExpect(status().isNoContent());
    get("/posts/" + root + "/replies", null)
        .andExpect(jsonPath("$.items", hasSize(1)))
        .andExpect(jsonPath("$.items[0].deleted").value(true))
        .andExpect(jsonPath("$.items[0].content").value(""))
        .andExpect(jsonPath("$.items[0].author").doesNotExist());
    get("/posts/" + leaf + "/thread", null).andExpect(jsonPath("$[1].deleted").value(true));
    delete("/posts/" + leaf, a);
    get("/posts/" + root + "/replies", null).andExpect(jsonPath("$.items", hasSize(0)));
  }

  @Test
  void quotesEmbedTheOriginalUntilItIsDeleted() throws Exception {
    Account a = register("a");
    Account b = register("b");
    long original = createPost(a, "original");
    long quote =
        id(post("/posts", b, "{\"content\": \"look\", \"quoteOfId\": %d}".formatted(original)));
    get("/posts/" + quote, null)
        .andExpect(jsonPath("$.quote.available").value(true))
        .andExpect(jsonPath("$.quote.content").value("original"));
    get("/posts/" + original, null).andExpect(jsonPath("$.quoteCount").value(1));
    delete("/posts/" + original, a);
    get("/posts/" + quote, null)
        .andExpect(jsonPath("$.quote.available").value(false))
        .andExpect(jsonPath("$.quote.content").value(""));
  }

  @Test
  void concurrentEditsAreDetected() {
    Account author = register("author");
    long id = createPost(author, "v1");
    Post mine = posts.findById(id).orElseThrow();
    Post theirs = posts.findById(id).orElseThrow();
    theirs.edit("theirs", Instant.now());
    posts.saveAndFlush(theirs);
    mine.edit("mine", Instant.now());
    assertThatThrownBy(() -> posts.saveAndFlush(mine))
        .isInstanceOf(OptimisticLockingFailureException.class);
    assertThat(posts.findById(id).orElseThrow().getContent()).isEqualTo("theirs");
  }
}
