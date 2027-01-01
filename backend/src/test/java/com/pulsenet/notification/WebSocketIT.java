package com.pulsenet.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pulsenet.support.IntegrationTest;
import java.lang.reflect.Type;
import java.util.Map;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.messaging.converter.JacksonJsonMessageConverter;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompFrameHandler;
import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.messaging.simp.stomp.StompSession;
import org.springframework.messaging.simp.stomp.StompSessionHandlerAdapter;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;

/** Uses a real WebSocket connection; pushes travel through Redis pub/sub like in production. */
class WebSocketIT extends IntegrationTest {

  @LocalServerPort int port;

  private WebSocketStompClient client;

  @BeforeEach
  void setUp() {
    client = new WebSocketStompClient(new StandardWebSocketClient());
    client.setMessageConverter(new JacksonJsonMessageConverter());
  }

  @AfterEach
  void tearDown() {
    client.stop();
  }

  private StompSession connect(String token, BlockingQueue<String> errors) throws Exception {
    StompHeaders headers = new StompHeaders();
    if (token != null) {
      headers.add("Authorization", "Bearer " + token);
    }
    return client
        .connectAsync(
            "ws://localhost:" + port + "/ws",
            new WebSocketHttpHeaders(),
            headers,
            new StompSessionHandlerAdapter() {
              @Override
              public void handleFrame(StompHeaders frameHeaders, Object payload) {
                errors.add(String.valueOf(frameHeaders.getFirst("message")));
              }

              @Override
              public void handleException(
                  StompSession session,
                  StompCommand command,
                  StompHeaders frameHeaders,
                  byte[] payload,
                  Throwable exception) {
                errors.add(exception.toString());
              }
            })
        .get(5, TimeUnit.SECONDS);
  }

  private BlockingQueue<Map<String, Object>> listen(Account account) throws Exception {
    BlockingQueue<Map<String, Object>> received = new LinkedBlockingQueue<>();
    StompSession session = connect(account.token(), new LinkedBlockingQueue<>());
    session.subscribe(
        "/user/queue/notifications",
        new StompFrameHandler() {
          @Override
          public Type getPayloadType(StompHeaders headers) {
            return Map.class;
          }

          @Override
          @SuppressWarnings("unchecked")
          public void handleFrame(StompHeaders headers, Object payload) {
            received.add((Map<String, Object>) payload);
          }
        });
    Thread.sleep(300); // The simple broker does not acknowledge subscriptions.
    return received;
  }

  @Test
  void notificationReachesOnlyItsRecipient() throws Exception {
    Account me = register("me");
    Account bystander = register("bystander");
    Account fan = register("fan");
    var mine = listen(me);
    var theirs = listen(bystander);
    long id = createPost(me, "live");
    post("/posts/" + id + "/likes", fan);

    Map<String, Object> pushed = mine.poll(5, TimeUnit.SECONDS);
    assertThat(pushed).isNotNull().containsEntry("type", "LIKE").containsEntry("read", false);
    assertThat(((Map<?, ?>) pushed.get("actor")).get("username")).isEqualTo(fan.username());
    assertThat(theirs.poll(500, TimeUnit.MILLISECONDS)).isNull();
  }

  @Test
  void connectionWithoutValidTokenIsRefused() {
    assertThatThrownBy(() -> connect(null, new LinkedBlockingQueue<>()))
        .isInstanceOf(ExecutionException.class);
    assertThatThrownBy(() -> connect("not-a-token", new LinkedBlockingQueue<>()))
        .isInstanceOf(ExecutionException.class);
  }

  @Test
  void foreignQueueCannotBeSubscribed() throws Exception {
    Account victim = register("victim");
    Account attacker = register("attacker");
    BlockingQueue<String> errors = new LinkedBlockingQueue<>();
    StompSession session = connect(attacker.token(), errors);
    session.subscribe(
        "/user/" + victim.id() + "/queue/notifications", new StompSessionHandlerAdapter() {});
    assertThat(errors.poll(5, TimeUnit.SECONDS)).isNotNull();
    Thread.sleep(200);
    assertThat(session.isConnected()).isFalse();
  }
}
