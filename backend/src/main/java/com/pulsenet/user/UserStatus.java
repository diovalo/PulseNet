package com.pulsenet.user;

public enum UserStatus {
  ACTIVE,
  /** Switched off by the owner; signing in again reactivates it. */
  DEACTIVATED,
  /** Switched off by a moderator. */
  SUSPENDED
}
