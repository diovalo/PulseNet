package com.pulsenet.feed;

import com.pulsenet.common.sql.Sql;
import com.pulsenet.common.web.CursorPage;
import com.pulsenet.feed.FeedRepository.FeedRow;
import com.pulsenet.post.PostQueries;
import com.pulsenet.post.PostReader;
import com.pulsenet.post.PostReader.Entry;
import com.pulsenet.post.PostResponse;
import com.pulsenet.profile.ProfileService;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class FeedService {

  private final FeedRepository repository;
  private final TrendingCache trending;
  private final PostQueries queries;
  private final PostReader reader;
  private final ProfileService profiles;

  public FeedService(
      FeedRepository repository,
      TrendingCache trending,
      PostQueries queries,
      PostReader reader,
      ProfileService profiles) {
    this.repository = repository;
    this.trending = trending;
    this.queries = queries;
    this.reader = reader;
    this.profiles = profiles;
  }

  @Transactional(readOnly = true)
  public CursorPage<PostResponse> following(long viewerId, Long cursor, int limit) {
    return page(repository.following(viewerId, from(cursor), limit + 1), limit, viewerId);
  }

  @Transactional(readOnly = true)
  public CursorPage<PostResponse> latest(Long viewerId, Long cursor, int limit) {
    return page(repository.latest(Sql.viewer(viewerId), from(cursor), limit + 1), limit, viewerId);
  }

  @Transactional(readOnly = true)
  public CursorPage<PostResponse> discover(Long viewerId, Long cursor, int limit) {
    return page(
        repository.discover(Sql.viewer(viewerId), from(cursor), limit + 1), limit, viewerId);
  }

  /**
   * Pages through a cached ranking. The cursor is a rank, not an id, because a decaying score has
   * no stable keyset. Filtering happens after slicing, so a page can be shorter than {@code limit}.
   */
  public CursorPage<PostResponse> trending(Long viewerId, Long cursor, int limit) {
    List<Long> ranking = trending.snapshot().postIds();
    int from = Math.clamp(cursor == null ? 0L : cursor, 0, ranking.size());
    int to = Math.min(from + limit, ranking.size());
    List<Long> visible = queries.filterVisible(ranking.subList(from, to), viewerId);
    return new CursorPage<>(
        reader.byIds(visible, viewerId), to < ranking.size() ? Integer.toString(to) : null);
  }

  public CursorPage<PostResponse> author(
      String username, boolean replies, Long viewerId, Long cursor, int limit) {
    long authorId = profiles.requireVisible(username, viewerId).id();
    List<FeedRow> rows =
        replies
            ? repository.authorReplies(authorId, from(cursor), limit + 1)
            : repository.author(authorId, Sql.viewer(viewerId), from(cursor), limit + 1);
    return page(rows, limit, viewerId);
  }

  private CursorPage<PostResponse> page(List<FeedRow> rows, int limit, Long viewerId) {
    CursorPage<FeedRow> page = CursorPage.of(rows, limit, FeedRow::cursor);
    // The same post can arrive several times (original plus reposts); keep the newest entry.
    Set<Long> seen = new HashSet<>();
    List<Entry> entries =
        page.items().stream()
            .filter(row -> row.visible() && seen.add(row.postId()))
            .map(row -> new Entry(row.postId(), row.repostedBy()))
            .toList();
    return page.withItems(reader.entries(entries, viewerId));
  }

  private static long from(Long cursor) {
    return cursor == null ? Long.MAX_VALUE : cursor;
  }
}
