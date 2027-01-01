package com.pulsenet.support;

import com.jayway.jsonpath.JsonPath;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.nio.file.Files;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.cache.CacheManager;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Base for tests against real PostgreSQL and Redis containers. The containers and the application
 * context are shared by all test classes; tests isolate themselves by creating their own users.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@Import(StatementCounter.class)
@TestPropertySource(
    properties = {
      // Inlined rather than dynamic, so that a subclass can override them.
      "spring.data.redis.host=${test.redis.host}",
      "spring.data.redis.port=${test.redis.port}",
      "management.server.port=",
      "pulsenet.rate-limit.enabled=false"
    })
public abstract class IntegrationTest {

  protected static final String PASSWORD = "integration-test-1";
  private static final AtomicInteger SEQUENCE = new AtomicInteger();

  static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17-alpine");

  @SuppressWarnings("resource")
  static final GenericContainer<?> REDIS =
      new GenericContainer<>("redis:7-alpine").withExposedPorts(6379);

  static {
    POSTGRES.start();
    REDIS.start();
  }

  @DynamicPropertySource
  static void properties(DynamicPropertyRegistry registry) {
    registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
    registry.add("spring.datasource.username", POSTGRES::getUsername);
    registry.add("spring.datasource.password", POSTGRES::getPassword);
    registry.add("test.redis.host", REDIS::getHost);
    registry.add("test.redis.port", REDIS::getFirstMappedPort);
    registry.add("pulsenet.media.directory", IntegrationTest::temporaryDirectory);
  }

  private static String temporaryDirectory() {
    try {
      return Files.createTempDirectory("pulsenet-media").toString();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  @Autowired protected MockMvc mvc;
  @Autowired protected JdbcTemplate jdbc;
  @Autowired protected CacheManager caches;
  @Autowired protected StatementCounter statements;

  /** A registered user with a valid access token. */
  public record Account(long id, String username, String token) {}

  protected static String uniqueName(String prefix) {
    return prefix + "_" + SEQUENCE.incrementAndGet();
  }

  protected Account register(String prefix) {
    String username = uniqueName(prefix);
    String body =
        """
        {"username": "%s", "email": "%s@test.local", "displayName": "%s", "password": "%s"}
        """
            .formatted(username, username, prefix, PASSWORD);
    String response = body(call(HttpMethod.POST, "/auth/register", null, body));
    return new Account(
        ((Number) JsonPath.read(response, "$.user.id")).longValue(),
        username,
        JsonPath.read(response, "$.accessToken"));
  }

  /** Registers a user, grants ADMIN directly in the database and signs in again. */
  protected Account registerAdmin() {
    Account account = register("admin");
    jdbc.update("INSERT INTO user_roles VALUES (?, 2)", account.id());
    String response =
        body(
            call(
                HttpMethod.POST,
                "/auth/login",
                null,
                "{\"login\": \"%s\", \"password\": \"%s\"}"
                    .formatted(account.username(), PASSWORD)));
    return new Account(account.id(), account.username(), JsonPath.read(response, "$.accessToken"));
  }

  protected ResultActions call(HttpMethod method, String path, Account as, String json) {
    // A URI object, so that escape sequences in a path are sent exactly as written.
    URI uri = URI.create("/api/v1" + path.replace(" ", "%20").replace("\"", "%22"));
    MockHttpServletRequestBuilder request = MockMvcRequestBuilders.request(method, uri);
    if (as != null) {
      request.header(HttpHeaders.AUTHORIZATION, "Bearer " + as.token());
    }
    if (json != null) {
      request.contentType(MediaType.APPLICATION_JSON).content(json);
    }
    try {
      return mvc.perform(request);
    } catch (Exception e) {
      throw new IllegalStateException(e);
    }
  }

  protected ResultActions get(String path, Account as) {
    return call(HttpMethod.GET, path, as, null);
  }

  protected ResultActions post(String path, Account as) {
    return call(HttpMethod.POST, path, as, null);
  }

  protected ResultActions post(String path, Account as, String json) {
    return call(HttpMethod.POST, path, as, json);
  }

  protected ResultActions put(String path, Account as, String json) {
    return call(HttpMethod.PUT, path, as, json);
  }

  protected ResultActions delete(String path, Account as) {
    return call(HttpMethod.DELETE, path, as, null);
  }

  protected static String body(ResultActions actions) {
    try {
      MvcResult result = actions.andReturn();
      return result.getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  protected static <T> T json(ResultActions actions, String path) {
    return JsonPath.read(body(actions), path);
  }

  protected long createPost(Account author, String content) {
    return id(post("/posts", author, "{\"content\": \"%s\"}".formatted(content)));
  }

  protected long reply(Account author, long parentId, String content) {
    return id(
        post(
            "/posts/" + parentId + "/replies", author, "{\"content\": \"%s\"}".formatted(content)));
  }

  protected static long id(ResultActions actions) {
    return ((Number) json(actions, "$.id")).longValue();
  }

  protected void follow(Account follower, Account followee) {
    post("/users/" + followee.id() + "/follow", follower);
  }

  protected void clearCaches() {
    caches.getCacheNames().forEach(name -> Objects.requireNonNull(caches.getCache(name)).clear());
  }

  protected int count(String sql, Object... args) {
    return Objects.requireNonNull(jdbc.queryForObject(sql, Integer.class, args));
  }
}
