package com.pulsenet.common.cache;

/** Cache names double as the Redis key segment: {@code pulsenet:v1:<cache>:<key>}. */
public final class CacheNames {

  public static final String PROFILES = "profiles";
  public static final String POSTS = "posts";
  public static final String TRENDING_POSTS = "trending-posts";
  public static final String TRENDING_HASHTAGS = "trending-hashtags";
  public static final String ACCOUNT_STATUS = "account-status";

  private CacheNames() {}
}
