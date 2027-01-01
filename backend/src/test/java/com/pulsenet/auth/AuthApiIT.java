package com.pulsenet.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pulsenet.support.IntegrationTest;
import jakarta.servlet.http.Cookie;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

class AuthApiIT extends IntegrationTest {

  private ResultActions login(String login, String password) {
    return post(
        "/auth/login",
        null,
        "{\"login\": \"%s\", \"password\": \"%s\"}".formatted(login, password));
  }

  private ResultActions withCookie(String path, Cookie cookie) throws Exception {
    return mvc.perform(
        MockMvcRequestBuilders.post("/api/v1/auth/" + path)
            .cookie(cookie)
            .header("X-PulseNet-Client", "test"));
  }

  private static Cookie refreshCookie(ResultActions actions) {
    MockHttpServletResponse response = actions.andReturn().getResponse();
    return response.getCookie(AuthController.REFRESH_COOKIE);
  }

  @Test
  void registrationSignsInAndStoresOnlyAHash() throws Exception {
    Account account = register("anna");
    get("/auth/me", account)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.username").value(account.username()))
        .andExpect(jsonPath("$.roles[0]").value("USER"));
    String hash =
        jdbc.queryForObject(
            "SELECT password_hash FROM users WHERE id = ?", String.class, account.id());
    assertThat(hash).startsWith("{bcrypt}").doesNotContain(PASSWORD);
  }

  @Test
  void refreshCookieIsProtected() throws Exception {
    Account account = register("cookie");
    login(account.username(), PASSWORD)
        .andExpect(status().isOk())
        .andExpect(header().string("Set-Cookie", containsString("HttpOnly")))
        .andExpect(header().string("Set-Cookie", containsString("SameSite=Strict")))
        .andExpect(header().string("Set-Cookie", containsString("Path=/api/v1/auth")))
        .andExpect(header().string("Cache-Control", "no-store"))
        .andExpect(jsonPath("$.refreshToken").doesNotExist());
  }

  @Test
  void duplicateUsernameAndMailAreRejected() throws Exception {
    Account account = register("dup");
    String body =
        "{\"username\": \"%s\", \"email\": \"%s\", \"displayName\": \"D\", \"password\": \"%s\"}";
    post("/auth/register", null, body.formatted(account.username(), "new@test.local", PASSWORD))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("USERNAME_TAKEN"));
    post(
            "/auth/register",
            null,
            body.formatted(uniqueName("dup"), account.username() + "@test.local", PASSWORD))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("EMAIL_TAKEN"));
    post("/auth/register", null, body.formatted("moderator", "m@test.local", PASSWORD))
        .andExpect(status().isConflict());
  }

  @Test
  void invalidRegistrationNamesTheFields() throws Exception {
    post("/auth/register", null, "{\"username\": \"a\", \"email\": \"x\", \"password\": \"short\"}")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
        .andExpect(jsonPath("$.errors.username").exists())
        .andExpect(jsonPath("$.errors.email").exists())
        .andExpect(jsonPath("$.errors.displayName").exists())
        .andExpect(jsonPath("$.errors.password").exists())
        .andExpect(jsonPath("$.correlationId").exists());
  }

  @Test
  void simultaneousRegistrationsOfOneNameHaveExactlyOneWinner() throws Exception {
    String username = uniqueName("race");
    AtomicInteger created = new AtomicInteger();
    AtomicInteger conflicts = new AtomicInteger();
    CountDownLatch start = new CountDownLatch(1);
    try (ExecutorService pool = Executors.newFixedThreadPool(8)) {
      for (int i = 0; i < 8; i++) {
        String mail = username + i + "@test.local";
        pool.submit(() -> {
          start.await();
          int status =
              post(
                      "/auth/register",
                      null,
                      "{\"username\": \"%s\", \"email\": \"%s\", \"displayName\": \"R\", \"password\": \"%s\"}"
                          .formatted(username, mail, PASSWORD))
                  .andReturn()
                  .getResponse()
                  .getStatus();
          (status == 201 ? created : conflicts).incrementAndGet();
          return null;
        });
      }
      start.countDown();
      pool.shutdown();
      assertThat(pool.awaitTermination(30, TimeUnit.SECONDS)).isTrue();
    }
    assertThat(created).hasValue(1);
    assertThat(conflicts).hasValue(7);
  }

  @Test
  void wrongPasswordAndUnknownUserAreIndistinguishable() {
    Account account = register("guess");
    String wrong = json(login(account.username(), "wrong-password"), "$.detail");
    String unknown = json(login("nobody_here", "wrong-password"), "$.detail");
    assertThat(wrong).isEqualTo(unknown);
  }

  @Test
  void loginWorksWithMailAddress() throws Exception {
    Account account = register("mail");
    login(account.username() + "@test.local", PASSWORD).andExpect(status().isOk());
  }

  @Test
  void rotatedTokenStillWorksDuringGraceButReuseLaterKillsTheFamily() throws Exception {
    Account account = register("rotate");
    Cookie first = refreshCookie(login(account.username(), PASSWORD));
    Cookie second = refreshCookie(withCookie("refresh", first).andExpect(status().isOk()));
    assertThat(second.getValue()).isNotEqualTo(first.getValue());
    withCookie("refresh", first).andExpect(status().isOk());

    jdbc.update(
        "UPDATE refresh_sessions SET rotated_at = rotated_at - interval '1 minute' WHERE token_hash = ?",
        com.pulsenet.security.TokenService.hash(first.getValue()));
    withCookie("refresh", first)
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("SESSION_EXPIRED"));
    // The revocation was committed although the request failed: the newest token is dead as well.
    withCookie("refresh", second).andExpect(status().isUnauthorized());
  }

  @Test
  void refreshNeedsCookieAndCustomHeader() throws Exception {
    mvc.perform(
            MockMvcRequestBuilders.post("/api/v1/auth/refresh")
                .cookie(new Cookie("pulsenet_refresh", "x")))
        .andExpect(status().isForbidden());
    mvc.perform(
            MockMvcRequestBuilders.post("/api/v1/auth/refresh").header("X-PulseNet-Client", "test"))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void logoutRevokesTheSessionAndClearsTheCookie() throws Exception {
    Account account = register("logout");
    Cookie cookie = refreshCookie(login(account.username(), PASSWORD));
    withCookie("logout", cookie)
        .andExpect(status().isNoContent())
        .andExpect(header().string("Set-Cookie", containsString("Max-Age=0")));
    withCookie("refresh", cookie).andExpect(status().isUnauthorized());
  }

  @Test
  void sessionsCanBeListedAndRevoked() throws Exception {
    Account account = register("sessions");
    login(account.username(), PASSWORD);
    get("/auth/sessions", account).andExpect(jsonPath("$", hasSize(2)));
    java.util.List<String> others =
        json(get("/auth/sessions", account), "$[?(@.current == false)].id");
    delete("/auth/sessions/" + others.getFirst(), account).andExpect(status().isNoContent());
    get("/auth/sessions", account)
        .andExpect(jsonPath("$", hasSize(1)))
        .andExpect(jsonPath("$[0].current").value(true));
    delete("/auth/sessions/" + others.getFirst(), account).andExpect(status().isNotFound());
  }

  @Test
  void sessionsOfOthersCannotBeRevoked() throws Exception {
    Account owner = register("owner");
    Account attacker = register("attacker");
    String id = json(get("/auth/sessions", owner), "$[0].id");
    delete("/auth/sessions/" + id, attacker).andExpect(status().isNotFound());
    get("/auth/sessions", owner).andExpect(jsonPath("$", hasSize(1)));
  }

  @Test
  void changingThePasswordEndsOtherSessions() throws Exception {
    Account account = register("password");
    Cookie other = refreshCookie(login(account.username(), PASSWORD));
    put(
            "/auth/password",
            account,
            "{\"currentPassword\": \"wrong\", \"newPassword\": \"brand-new-secret\"}")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("WRONG_PASSWORD"));
    put(
            "/auth/password",
            account,
            "{\"currentPassword\": \"%s\", \"newPassword\": \"brand-new-secret\"}"
                .formatted(PASSWORD))
        .andExpect(status().isNoContent());
    withCookie("refresh", other).andExpect(status().isUnauthorized());
    login(account.username(), PASSWORD).andExpect(status().isUnauthorized());
    login(account.username(), "brand-new-secret").andExpect(status().isOk());
  }

  @Test
  void deactivationHidesTheAccountUntilTheNextLogin() throws Exception {
    Account account = register("leaving");
    get("/users/" + account.username(), null).andExpect(status().isOk());
    post("/auth/deactivate", account, "{\"password\": \"%s\"}".formatted(PASSWORD))
        .andExpect(status().isNoContent());
    get("/users/" + account.username(), null).andExpect(status().isNotFound());
    get("/auth/me", account).andExpect(status().isUnauthorized());
    login(account.username(), PASSWORD).andExpect(status().isOk());
    get("/users/" + account.username(), null).andExpect(status().isOk());
  }

  @Test
  void manipulatedTokenIsRejected() throws Exception {
    Account account = register("forge");
    String[] parts = account.token().split("\\.");
    String forged = parts[0] + "." + parts[1] + "." + "A".repeat(parts[2].length());
    get("/auth/me", new Account(account.id(), account.username(), forged))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
  }

  @Test
  void corsAllowsOnlyConfiguredOrigins() throws Exception {
    mvc.perform(
            MockMvcRequestBuilders.options("/api/v1/auth/refresh")
                .header("Origin", "https://evil.example")
                .header("Access-Control-Request-Method", "POST")
                .header("Access-Control-Request-Headers", "X-PulseNet-Client"))
        .andExpect(status().isForbidden());
    mvc.perform(
            MockMvcRequestBuilders.options("/api/v1/auth/refresh")
                .header("Origin", "http://localhost:5173")
                .header("Access-Control-Request-Method", "POST"))
        .andExpect(status().isOk())
        .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"));
  }

  @Test
  void correlationIdIsEchoedOnlyWhenHarmless() throws Exception {
    mvc.perform(
            MockMvcRequestBuilders.get("/api/v1/feed/latest")
                .header("X-Correlation-ID", "trace-12345678"))
        .andExpect(header().string("X-Correlation-ID", "trace-12345678"));
    String replaced =
        mvc.perform(
                MockMvcRequestBuilders.get("/api/v1/feed/latest")
                    .header("X-Correlation-ID", "bad value\nforged log line"))
            .andReturn()
            .getResponse()
            .getHeader("X-Correlation-ID");
    assertThat(replaced).matches("[0-9a-f-]{36}");
  }

  @Test
  void malformedJsonIsABadRequest() throws Exception {
    mvc.perform(
            MockMvcRequestBuilders.post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{oops"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("BAD_REQUEST"));
  }
}
