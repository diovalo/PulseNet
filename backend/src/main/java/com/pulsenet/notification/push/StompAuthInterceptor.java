package com.pulsenet.notification.push;

import com.pulsenet.security.ActiveAccountJwtConverter;
import org.springframework.http.HttpHeaders;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.stereotype.Component;

/**
 * Authenticates the STOMP CONNECT frame with the access token.
 *
 * <p>Browsers cannot set headers on the WebSocket handshake, and a token in the URL would end up in
 * access logs. Afterwards the socket may only subscribe to its own notification queue; it can never
 * send messages.
 */
@Component
class StompAuthInterceptor implements ChannelInterceptor {

  private static final String BEARER = "Bearer ";
  private static final String ALLOWED_DESTINATION = "/user" + WebSocketDelivery.QUEUE;

  private final JwtDecoder decoder;
  private final ActiveAccountJwtConverter converter;

  StompAuthInterceptor(JwtDecoder decoder, ActiveAccountJwtConverter converter) {
    this.decoder = decoder;
    this.converter = converter;
  }

  @Override
  public Message<?> preSend(Message<?> message, MessageChannel channel) {
    StompHeaderAccessor accessor =
        MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
    if (accessor == null || accessor.getCommand() == null) {
      return message; // Heartbeat
    }
    switch (accessor.getCommand()) {
      case CONNECT, STOMP -> authenticate(accessor);
      case SUBSCRIBE -> {
        if (accessor.getUser() == null || !ALLOWED_DESTINATION.equals(accessor.getDestination())) {
          throw new MessageDeliveryException("Subscription not allowed");
        }
      }
      case SEND -> throw new MessageDeliveryException("Sending is not allowed");
      default -> {
        // UNSUBSCRIBE, DISCONNECT and acknowledgements need no authorisation.
      }
    }
    return message;
  }

  private void authenticate(StompHeaderAccessor accessor) {
    String header = accessor.getFirstNativeHeader(HttpHeaders.AUTHORIZATION);
    if (header == null || !header.startsWith(BEARER)) {
      throw new MessageDeliveryException("Missing access token");
    }
    try {
      accessor.setUser(converter.convert(decoder.decode(header.substring(BEARER.length()))));
    } catch (JwtException | AuthenticationException e) {
      throw new MessageDeliveryException("Invalid access token");
    }
  }
}
