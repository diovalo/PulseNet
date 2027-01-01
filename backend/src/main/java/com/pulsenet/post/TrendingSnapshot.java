package com.pulsenet.post;

import java.util.List;

/** Ranked post ids, cached as one value so that all pages of a scroll share the same ranking. */
public record TrendingSnapshot(List<Long> postIds) {}
