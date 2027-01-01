package com.pulsenet.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pulsenet.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.TestPropertySource;

/** Starts the whole application against a port where no Redis is listening. */
@TestPropertySource(
    properties = {
      "spring.data.redis.port=1",
      "spring.data.redis.host=localhost",
      "pulsenet.rate-limit.enabled=true",
      "pulsenet.rate-limit.login-attempts=3",
      "pulsenet.rate-limit.registrations=100"
    })
@DirtiesContext
class RedisOutageIT extends IntegrationTest {

  @Test
  void applicationStaysUsableAndKeepsLimitingLogins() throws Exception {
    Account a = register("a");
    Account b = register("b");
    long id = createPost(a, "no redis");
    get("/posts/" + id, null).andExpect(status().isOk());
    get("/feed/trending", null).andExpect(status().isOk());
    post("/posts/" + id + "/likes", b).andExpect(jsonPath("$.likeCount").value(1));
    get("/posts/" + id, null).andExpect(jsonPath("$.likeCount").value(1));
    get("/notifications/unread-count", a).andExpect(jsonPath("$.count").value(1));

    int last = 0;
    for (int i = 0; i < 4; i++) {
      last =
          post("/auth/login", null, "{\"login\": \"x\", \"password\": \"y\"}")
              .andReturn()
              .getResponse()
              .getStatus();
    }
    assertThat(last).isEqualTo(429);
  }
}
