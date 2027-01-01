package com.pulsenet.notification.push;

import com.pulsenet.notification.NotificationRepository.Addressed;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * Announces a notification to all application instances through Redis pub/sub, because the
 * recipient's WebSocket may be connected to any of them. Without Redis, delivery is limited to this
 * instance.
 */
@Component
public class NotificationPublisher {

  static final String CHANNEL = "pulsenet:v1:notifications";
  private static final Logger log = LoggerFactory.getLogger(NotificationPublisher.class);

  private final StringRedisTemplate redis;
  private final JsonMapper mapper;
  private final WebSocketDelivery delivery;

  public NotificationPublisher(
      StringRedisTemplate redis, JsonMapper mapper, WebSocketDelivery delivery) {
    this.redis = redis;
    this.mapper = mapper;
    this.delivery = delivery;
  }

  /** Runs after the commit and therefore must never throw: the user's action has succeeded. */
  public void publish(Addressed addressed) {
    try {
      redis.convertAndSend(CHANNEL, mapper.writeValueAsString(addressed));
    } catch (RuntimeException e) {
      log.warn("Redis pub/sub unavailable, delivering locally: {}", e.toString());
      deliverLocally(addressed);
    }
  }

  private void deliverLocally(Addressed addressed) {
    try {
      delivery.deliver(addressed);
    } catch (RuntimeException e) {
      log.warn("Live delivery failed for notification {}", addressed.notification().id(), e);
    }
  }
}
