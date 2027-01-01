package com.pulsenet.auth;

import java.time.Instant;
import java.util.UUID;

public record SessionResponse(
    UUID id,
    String userAgent,
    String ipAddress,
    Instant lastActiveAt,
    Instant expiresAt,
    boolean current) {}
