package com.pulsenet.bookmark;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.pulsenet.bookmark.BookmarkRepository.Row;
import com.pulsenet.exception.ApiException;
import com.pulsenet.post.PostReader;
import com.pulsenet.post.PostResponse;
import com.pulsenet.post.PostService;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class BookmarkServiceTest {

  @Mock BookmarkRepository repository;
  @Mock PostService posts;
  @Mock PostReader reader;
  @InjectMocks BookmarkService service;

  @Test
  void onlyVisiblePostsCanBeSaved() {
    when(posts.requireVisible(5, 1L)).thenThrow(ApiException.notFound("Post"));
    assertThatThrownBy(() -> service.add(1, 5)).isInstanceOf(ApiException.class);
    verify(repository, never()).add(anyLong(), anyLong());
  }

  @Test
  void bookmarkOfAHiddenPostCanStillBeRemoved() {
    service.remove(1, 5);
    verify(repository).remove(1, 5);
    verifyNoInteractions(posts);
  }

  @Test
  void cursorIsTheBookmarkIdNotThePostId() {
    when(repository.page(1, Long.MAX_VALUE, 2)).thenReturn(List.of(new Row(9, 50), new Row(8, 60)));
    when(reader.byIds(List.of(50L), 1L)).thenReturn(List.of(mock(PostResponse.class)));
    var page = service.list(1, null, 1);
    assertThat(page.items()).hasSize(1);
    assertThat(page.nextCursor()).isEqualTo("9");
  }
}
