package com.pulsenet.search;

import java.util.List;

public record TrendingTags(List<TrendingTag> tags) {

  public record TrendingTag(String tag, long postCount, long authorCount) {}

  public record TagCount(String tag, long postCount) {}
}
