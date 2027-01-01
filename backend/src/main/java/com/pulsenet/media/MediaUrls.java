package com.pulsenet.media;

import java.util.UUID;

public final class MediaUrls {

  private MediaUrls() {}

  public static String of(UUID mediaId) {
    return mediaId == null ? null : "/api/v1/media/" + mediaId;
  }
}
