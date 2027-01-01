package com.pulsenet.moderation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pulsenet.support.IntegrationTest;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessException;

class AdminApiIT extends IntegrationTest {

  private long report(Account reporter, long postId) {
    post("/posts/" + postId + "/reports", reporter, "{\"reason\": \"SPAM\", \"details\": \"ads\"}");
    return count(
        "SELECT id FROM reports WHERE reporter_id = ? ORDER BY id DESC LIMIT 1", reporter.id());
  }

  @Test
  void ordinaryUsersAndVisitorsAreLockedOut() throws Exception {
    Account user = register("user");
    for (String path : List.of("/admin/stats", "/admin/users", "/admin/reports", "/admin/audit")) {
      get(path, user).andExpect(status().isForbidden());
      get(path, null).andExpect(status().isUnauthorized());
    }
    post("/admin/users/" + user.id() + "/suspend", user, "{}").andExpect(status().isForbidden());
  }

  @Test
  void suspensionTakesEffectImmediatelyAndCanBeLifted() throws Exception {
    Account admin = registerAdmin();
    Account user = register("troll");
    long post = createPost(user, "trolling");
    get("/auth/me", user).andExpect(status().isOk()); // status is now cached
    post("/admin/users/" + user.id() + "/suspend", admin, "{\"note\": \"repeated spam\"}")
        .andExpect(status().isNoContent());

    get("/auth/me", user).andExpect(status().isUnauthorized());
    get("/users/" + user.username(), null).andExpect(status().isNotFound());
    List<Integer> latest = json(get("/feed/latest?limit=50", null), "$.items[*].id");
    assertThat(latest).doesNotContain((int) post);
    post(
            "/auth/login",
            null,
            "{\"login\": \"%s\", \"password\": \"%s\"}".formatted(user.username(), PASSWORD))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("ACCOUNT_SUSPENDED"));
    get("/admin/users?status=SUSPENDED&q=" + user.username(), admin)
        .andExpect(jsonPath("$.items", hasSize(1)));

    post("/admin/users/" + user.id() + "/reinstate", admin, "{}").andExpect(status().isNoContent());
    get("/auth/me", user).andExpect(status().isOk());
    post("/admin/users/" + user.id() + "/reinstate", admin, "{}").andExpect(status().isConflict());
    post("/admin/users/" + admin.id() + "/suspend", admin, "{}").andExpect(status().isForbidden());
    get("/admin/audit?limit=2", admin)
        .andExpect(jsonPath("$.items[*].action", contains("REINSTATE_USER", "SUSPEND_USER")))
        .andExpect(jsonPath("$.items[1].note").value("repeated spam"));
  }

  @Test
  void removingAReportedPostClosesAllItsReports() throws Exception {
    Account admin = registerAdmin();
    Account author = register("author");
    long post = createPost(author, "bad post");
    long first = report(register("r1"), post);
    long second = report(register("r2"), post);
    get("/admin/reports?limit=1", admin)
        .andExpect(jsonPath("$.items[0].id").value((int) second))
        .andExpect(jsonPath("$.items[0].postContent").value("bad post"));
    post("/admin/reports/" + first + "/resolve", admin, "{\"decision\": \"REMOVE_POST\"}")
        .andExpect(status().isNoContent());
    get("/posts/" + post, null).andExpect(status().isNotFound());
    get("/users/" + author.username(), null).andExpect(jsonPath("$.postCount").value(0));
    post("/admin/reports/" + second + "/resolve", admin, "{\"decision\": \"DISMISS\"}")
        .andExpect(status().isConflict());
    get("/admin/reports?status=ACTIONED&limit=2", admin)
        .andExpect(jsonPath("$.items[0].resolvedBy").value(admin.username()))
        .andExpect(jsonPath("$.items[0].postDeleted").value(true));
  }

  @Test
  void dismissAndSuspendDecisions() throws Exception {
    Account admin = registerAdmin();
    Account author = register("author");
    long harmless = createPost(author, "fine");
    long report = report(register("r"), harmless);
    post("/admin/reports/" + report + "/resolve", admin, "{\"decision\": \"DISMISS\"}")
        .andExpect(status().isNoContent());
    get("/posts/" + harmless, null).andExpect(status().isOk());

    Account reporter = register("r");
    post("/users/" + author.id() + "/reports", reporter, "{\"reason\": \"HARASSMENT\"}")
        .andExpect(status().isAccepted());
    long accountReport = count("SELECT id FROM reports WHERE reporter_id = ?", reporter.id());
    post("/admin/reports/" + accountReport + "/resolve", admin, "{\"decision\": \"REMOVE_POST\"}")
        .andExpect(status().isBadRequest());
    post("/admin/reports/" + accountReport + "/resolve", admin, "{\"decision\": \"SUSPEND_USER\"}")
        .andExpect(status().isNoContent());
    get("/users/" + author.username(), null).andExpect(status().isNotFound());
  }

  @Test
  void reportRules() throws Exception {
    Account author = register("author");
    Account reporter = register("reporter");
    long post = createPost(author, "x");
    report(reporter, post);
    report(reporter, post);
    assertThat(count("SELECT count(*) FROM reports WHERE post_id = ?", post)).isEqualTo(1);
    post("/posts/" + post + "/reports", author, "{\"reason\": \"SPAM\"}")
        .andExpect(status().isBadRequest());
    post("/posts/" + post + "/reports", reporter, "{}")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errors.reason").exists());
    post("/users/999999999/reports", reporter, "{\"reason\": \"SPAM\"}")
        .andExpect(status().isNotFound());
  }

  @Test
  void adminCanRemoveAnyPostDirectly() throws Exception {
    Account admin = registerAdmin();
    long post = createPost(register("author"), "x");
    delete("/admin/posts/" + post + "?note=direct", admin).andExpect(status().isNoContent());
    get("/posts/" + post, null).andExpect(status().isNotFound());
    delete("/admin/posts/999999999", admin).andExpect(status().isNotFound());
  }

  @Test
  void statisticsSeparateRegisteredFromSeededUsers() throws Exception {
    Account admin = registerAdmin();
    get("/admin/stats", admin)
        .andExpect(jsonPath("$.registeredUsers").isNumber())
        .andExpect(jsonPath("$.seededUsers").isNumber())
        .andExpect(jsonPath("$.postsPerDay", hasSize(14)));
  }

  @Test
  void auditTrailCannotBeRewritten() {
    Account admin = registerAdmin();
    Account user = register("user");
    post("/admin/users/" + user.id() + "/suspend", admin, "{}");
    assertThatThrownBy(() -> jdbc.update("UPDATE moderation_actions SET note = 'changed'"))
        .isInstanceOf(DataAccessException.class)
        .hasMessageContaining("append-only");
    assertThatThrownBy(() -> jdbc.update("DELETE FROM moderation_actions"))
        .isInstanceOf(DataAccessException.class);
  }
}
