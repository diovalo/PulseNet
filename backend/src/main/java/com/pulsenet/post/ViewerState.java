package com.pulsenet.post;

import java.util.Set;

/**
 * What one viewer has done with a set of posts, and which of their authors are hidden from them.
 */
record ViewerState(
    Set<Long> liked, Set<Long> reposted, Set<Long> bookmarked, Set<Long> hiddenAuthors) {

  static final ViewerState ANONYMOUS = new ViewerState(Set.of(), Set.of(), Set.of(), Set.of());
}
