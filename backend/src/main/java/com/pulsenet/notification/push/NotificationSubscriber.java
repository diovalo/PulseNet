package com.pulsenet.notification.push;

import com.pulsenet.notification.NotificationRepository.Addressed;
import java.util.concurrent.atomic.AtomicBoolean;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.SmartLifecycle;
import org.springframework.data.redis.connection.MessageListener;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * Receives announcements from all instances and hands them to locally connected clients.
 *
 * <p>The Redis listener container is started by hand, because letting Spring start it would make
 * the whole application fail to boot while Redis is down. Redis is not a critical dependency, so
 * the subscription is retried in the background instead.
 */
@Component
class NotificationSubscriber implements SmartLifecycle {

  private static final Logger log = LoggerFactory.getLogger(NotificationSubscriber.class);

  private final RedisMessageListenerContainer container = new RedisMessageListenerContainer();
  private final AtomicBoolean running = new AtomicBoolean();

  NotificationSubscriber(
      RedisConnectionFactory connectionFactory, JsonMapper mapper, WebSocketDelivery delivery) {
    MessageListener listener =
        (message, pattern) -> {
          try {
            delivery.deliver(mapper.readValue(message.getBody(), Addressed.class));
          } catch (RuntimeException e) {
            log.warn("Dropping notification announcement: {}", e.toString());
          }
        };
    container.setConnectionFactory(connectionFactory);
    container.addMessageListener(listener, ChannelTopic.of(NotificationPublisher.CHANNEL));
    container.afterPropertiesSet();
  }

  @Override
  public void start() {
    running.set(true);
    ensureSubscribed();
  }

  /** Once connected, the container itself recovers from lost connections. */
  @Scheduled(initialDelay = 15_000, fixedDelay = 15_000)
  void ensureSubscribed() {
    if (!running.get() || container.isRunning()) {
      return;
    }
    try {
      container.start();
      log.info("Subscribed to notification announcements");
    } catch (RuntimeException e) {
      log.warn("Cannot subscribe to Redis yet, will retry: {}", e.toString());
    }
  }

  @Override
  public void stop() {
    running.set(false);
    try {
      container.destroy();
    } catch (Exception e) {
      log.debug("Redis listener did not stop cleanly", e);
    }
  }

  @Override
  public boolean isRunning() {
    return running.get();
  }
}
