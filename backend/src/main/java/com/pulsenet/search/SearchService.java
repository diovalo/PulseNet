package com.pulsenet.search;

import com.pulsenet.common.sql.Sql;
import com.pulsenet.common.web.CursorPage;
import com.pulsenet.post.PostReader;
import com.pulsenet.post.PostResponse;
import com.pulsenet.profile.UserSummary;
import com.pulsenet.search.TrendingTags.TagCount;
import com.pulsenet.search.TrendingTags.TrendingTag;
import java.util.List;
import java.util.Locale;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SearchService {

  static final int MAX_RECENT = 10;

  /** Ranked lists page by offset. The cap keeps the discarded rows, and so the cost, small. */
  private static final int MAX_OFFSET = 500;

  private final SearchRepository repository;
  private final TrendingTagsCache trendingTags;
  private final PostReader reader;

  public SearchService(
      SearchRepository repository, TrendingTagsCache trendingTags, PostReader reader) {
    this.repository = repository;
    this.trendingTags = trendingTags;
    this.reader = reader;
  }

  public CursorPage<UserSummary> users(String query, Long viewerId, Long cursor, int limit) {
    int offset = offset(cursor);
    String term = normalise(query, "@");
    return ranked(repository.users(term, Sql.viewer(viewerId), offset, limit + 1), offset, limit);
  }

  public CursorPage<TagCount> hashtags(String query, Long cursor, int limit) {
    int offset = offset(cursor);
    return ranked(repository.hashtags(normalise(query, "#"), offset, limit + 1), offset, limit);
  }

  @Transactional(readOnly = true)
  public CursorPage<PostResponse> posts(String query, Long viewerId, Long cursor, int limit) {
    List<Long> ids = repository.posts(query.strip(), Sql.viewer(viewerId), from(cursor), limit + 1);
    return hydrate(ids, viewerId, limit);
  }

  @Transactional(readOnly = true)
  public CursorPage<PostResponse> postsByHashtag(
      String tag, Long viewerId, Long cursor, int limit) {
    List<Long> ids =
        repository.postsByHashtag(
            normalise(tag, "#"), Sql.viewer(viewerId), from(cursor), limit + 1);
    return hydrate(ids, viewerId, limit);
  }

  public List<TrendingTag> trendingHashtags(int limit) {
    return trendingTags.get().tags().stream().limit(limit).toList();
  }

  @Transactional
  public List<String> remember(long userId, String query) {
    repository.remember(userId, query.strip());
    repository.trimRecent(userId, MAX_RECENT);
    return repository.recent(userId, MAX_RECENT);
  }

  public List<String> recent(long userId) {
    return repository.recent(userId, MAX_RECENT);
  }

  /** Forgets one query, or the whole history when {@code query} is null. */
  @Transactional
  public void forget(long userId, String query) {
    if (query == null) {
      repository.forgetAll(userId);
    } else {
      repository.forget(userId, query);
    }
  }

  private CursorPage<PostResponse> hydrate(List<Long> ids, Long viewerId, int limit) {
    CursorPage<Long> page = CursorPage.of(ids, limit, Long::longValue);
    return page.withItems(reader.byIds(page.items(), viewerId));
  }

  private static <T> CursorPage<T> ranked(List<T> rows, int offset, int limit) {
    boolean more = rows.size() > limit && offset + limit <= MAX_OFFSET;
    List<T> items = rows.stream().limit(limit).toList();
    return new CursorPage<>(items, more ? Integer.toString(offset + limit) : null);
  }

  private static String normalise(String query, String prefix) {
    String term = query.strip().toLowerCase(Locale.ROOT);
    return term.startsWith(prefix) ? term.substring(1) : term;
  }

  private static int offset(Long cursor) {
    return cursor == null ? 0 : Math.clamp(cursor, 0, MAX_OFFSET);
  }

  private static long from(Long cursor) {
    return cursor == null ? Long.MAX_VALUE : cursor;
  }
}
