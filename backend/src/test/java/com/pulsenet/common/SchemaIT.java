package com.pulsenet.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pulsenet.support.IntegrationTest;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

class SchemaIT extends IntegrationTest {

  @Autowired Flyway flyway;

  @Test
  void allMigrationsAreAppliedAndValid() {
    assertThat(flyway.info().pending()).isEmpty();
    assertThat(flyway.info().applied()).hasSizeGreaterThanOrEqualTo(3);
    assertThat(flyway.validateWithResult().validationSuccessful).isTrue();
  }

  @Test
  void theDatabaseItselfRefusesInconsistentData() {
    long a = register("a").id();
    long b = register("b").id();
    assertRejected("INSERT INTO follows (follower_id, followee_id) VALUES (?, ?)", a, a);
    assertRejected("INSERT INTO blocks (blocker_id, blocked_id) VALUES (?, ?)", a, a);
    jdbc.update("INSERT INTO follows (follower_id, followee_id) VALUES (?, ?)", a, b);
    assertRejected("INSERT INTO follows (follower_id, followee_id) VALUES (?, ?)", a, b);
    assertRejected("INSERT INTO likes (user_id, post_id) VALUES (?, ?)", a, -1L);
    assertRejected("UPDATE profiles SET follower_count = -1 WHERE user_id = ?", a);
    assertRejected("UPDATE users SET username = 'Not Valid' WHERE id = ?", a);
    assertRejected("INSERT INTO posts (author_id, content, parent_id) VALUES (?, 'x', 1)", a);
  }

  @Test
  void healthAndApiDescriptionAreAvailable() throws Exception {
    mvc.perform(MockMvcRequestBuilders.get("/actuator/health/readiness"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("UP"));
    mvc.perform(MockMvcRequestBuilders.get("/api/v1/openapi"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.paths['/api/v1/posts'].post").exists());
    mvc.perform(MockMvcRequestBuilders.get("/actuator/env")).andExpect(status().isNotFound());
  }

  private void assertRejected(String sql, Object... args) {
    assertThatThrownBy(() -> jdbc.update(sql, args))
        .isInstanceOf(DataIntegrityViolationException.class);
  }
}
