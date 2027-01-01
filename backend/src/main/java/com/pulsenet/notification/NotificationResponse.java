package com.pulsenet.notification;

import com.pulsenet.post.PostCore;
import java.time.Instant;

public record NotificationResponse(
    long id,
    NotificationType type,
    PostCore.Author actor,
    Long postId,
    String postExcerpt,
    Instant createdAt,
    boolean read) {}
