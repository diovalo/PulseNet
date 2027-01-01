package com.pulsenet.auth;

/** Where a session was opened from; shown to its owner in the session list. */
public record ClientInfo(String userAgent, String ipAddress) {

  private static final int MAX_USER_AGENT = 255;

  public ClientInfo {
    if (userAgent != null && userAgent.length() > MAX_USER_AGENT) {
      userAgent = userAgent.substring(0, MAX_USER_AGENT);
    }
  }
}
