package com.pulsenet.notification.push;

import com.pulsenet.notification.NotificationRepository.Addressed;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;

/** Sends to the recipient's private queue; Spring resolves it to that user's sessions only. */
@Component
public class WebSocketDelivery {

  static final String QUEUE = "/queue/notifications";

  private final SimpMessagingTemplate messaging;

  public WebSocketDelivery(SimpMessagingTemplate messaging) {
    this.messaging = messaging;
  }

  public void deliver(Addressed addressed) {
    messaging.convertAndSendToUser(
        Long.toString(addressed.recipientId()), QUEUE, addressed.notification());
  }
}
