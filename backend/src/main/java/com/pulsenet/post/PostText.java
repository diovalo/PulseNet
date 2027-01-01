package com.pulsenet.post;

import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Extracts hashtags and mentions. The web client uses the same patterns to render links. */
public final class PostText {

  public static final int MAX_LENGTH = 500;
  static final int MAX_TAGS = 10;
  static final int MAX_MENTIONS = 10;

  /** At least one letter, so "#1" and "#2026" are not tags. */
  private static final Pattern HASHTAG =
      Pattern.compile(
          "(?<![\\p{L}\\p{N}_#&/])#(?=[\\p{N}_]*\\p{L})([\\p{L}\\p{N}_]{1,50})(?![\\p{L}\\p{N}_])");

  /** The look-behind keeps e-mail addresses from being read as mentions. */
  private static final Pattern MENTION =
      Pattern.compile("(?<![A-Za-z0-9_@.])@([A-Za-z0-9_]{3,30})(?![A-Za-z0-9_])");

  private PostText() {}

  public static Set<String> hashtags(String content) {
    return extract(HASHTAG, content, MAX_TAGS);
  }

  public static Set<String> mentions(String content) {
    return extract(MENTION, content, MAX_MENTIONS);
  }

  private static Set<String> extract(Pattern pattern, String content, int limit) {
    Set<String> found = new LinkedHashSet<>();
    Matcher matcher = pattern.matcher(content);
    while (found.size() < limit && matcher.find()) {
      found.add(matcher.group(1).toLowerCase(Locale.ROOT));
    }
    return found;
  }
}
