package com.pulsenet.bookmark;

import com.pulsenet.bookmark.BookmarkRepository.Row;
import com.pulsenet.common.web.CursorPage;
import com.pulsenet.post.PostReader;
import com.pulsenet.post.PostResponse;
import com.pulsenet.post.PostService;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Bookmarks are private: no count is published and no notification is sent. */
@Service
public class BookmarkService {

  private final BookmarkRepository repository;
  private final PostService posts;
  private final PostReader reader;

  public BookmarkService(BookmarkRepository repository, PostService posts, PostReader reader) {
    this.repository = repository;
    this.posts = posts;
    this.reader = reader;
  }

  @Transactional
  public void add(long userId, long postId) {
    posts.requireVisible(postId, userId);
    repository.add(userId, postId);
  }

  /** Also works for posts that have been deleted or hidden since. */
  @Transactional
  public void remove(long userId, long postId) {
    repository.remove(userId, postId);
  }

  @Transactional(readOnly = true)
  public CursorPage<PostResponse> list(long userId, Long cursor, int limit) {
    List<Row> rows = repository.page(userId, cursor == null ? Long.MAX_VALUE : cursor, limit + 1);
    CursorPage<Row> page = CursorPage.of(rows, limit, Row::cursor);
    List<Long> ids = page.items().stream().map(Row::postId).toList();
    return page.withItems(reader.byIds(ids, userId));
  }
}
