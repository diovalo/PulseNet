package com.pulsenet.notification.push;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.pulsenet.security.ActiveAccountJwtConverter;
import java.security.Principal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

@ExtendWith(MockitoExtension.class)
class StompAuthInterceptorTest {

  @Mock JwtDecoder decoder;
  @Mock ActiveAccountJwtConverter converter;
  @InjectMocks StompAuthInterceptor interceptor;

  private final MessageChannel channel = mock(MessageChannel.class);

  private static StompHeaderAccessor frame(StompCommand command) {
    StompHeaderAccessor accessor = StompHeaderAccessor.create(command);
    accessor.setLeaveMutable(true);
    return accessor;
  }

  private Message<?> send(StompHeaderAccessor accessor) {
    return interceptor.preSend(
        MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders()), channel);
  }

  @Test
  void connectWithAValidTokenSetsTheUser() {
    Jwt jwt = Jwt.withTokenValue("good").header("alg", "x").subject("5").build();
    when(decoder.decode("good")).thenReturn(jwt);
    when(converter.convert(jwt)).thenReturn(new JwtAuthenticationToken(jwt));
    StompHeaderAccessor accessor = frame(StompCommand.CONNECT);
    accessor.setNativeHeader("Authorization", "Bearer good");
    send(accessor);
    assertThat(accessor.getUser().getName()).isEqualTo("5");
  }

  @Test
  void connectWithoutOrWithABadTokenIsRefused() {
    assertThatThrownBy(() -> send(frame(StompCommand.CONNECT)))
        .isInstanceOf(MessageDeliveryException.class);
    when(decoder.decode("bad")).thenThrow(new BadJwtException("bad"));
    StompHeaderAccessor accessor = frame(StompCommand.CONNECT);
    accessor.setNativeHeader("Authorization", "Bearer bad");
    assertThatThrownBy(() -> send(accessor)).isInstanceOf(MessageDeliveryException.class);
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "/queue/notifications",
        "/queue/notifications-user123",
        "/user/7/queue/notifications",
        "/user/queue/other",
        "/topic/all"
      })
  void onlyTheOwnQueueCanBeSubscribed(String destination) {
    StompHeaderAccessor accessor = frame(StompCommand.SUBSCRIBE);
    accessor.setUser((Principal) () -> "5");
    accessor.setDestination(destination);
    assertThatThrownBy(() -> send(accessor)).isInstanceOf(MessageDeliveryException.class);
  }

  @Test
  void subscriptionNeedsAnAuthenticatedUser() {
    StompHeaderAccessor accessor = frame(StompCommand.SUBSCRIBE);
    accessor.setDestination("/user/queue/notifications");
    assertThatThrownBy(() -> send(accessor)).isInstanceOf(MessageDeliveryException.class);
    accessor.setUser((Principal) () -> "5");
    assertThat(send(accessor)).isNotNull();
  }

  @Test
  void clientsCannotSend() {
    StompHeaderAccessor accessor = frame(StompCommand.SEND);
    accessor.setUser((Principal) () -> "5");
    assertThatThrownBy(() -> send(accessor)).isInstanceOf(MessageDeliveryException.class);
    assertThat(send(frame(StompCommand.DISCONNECT))).isNotNull();
  }
}
