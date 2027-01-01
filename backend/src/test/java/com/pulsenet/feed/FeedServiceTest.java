package com.pulsenet.feed;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pulsenet.feed.FeedRepository.FeedRow;
import com.pulsenet.post.PostCore;
import com.pulsenet.post.PostQueries;
import com.pulsenet.post.PostReader;
import com.pulsenet.post.PostReader.Entry;
import com.pulsenet.post.TrendingSnapshot;
import com.pulsenet.profile.ProfileService;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class FeedServiceTest {

  private static final PostCore.Author REPOSTER = new PostCore.Author(9, "r", "R", null);

  @Mock FeedRepository repository;
  @Mock TrendingCache trending;
  @Mock PostQueries queries;
  @Mock PostReader reader;
  @Mock ProfileService profiles;
  @InjectMocks FeedService service;

  @Test
  void samePostAppearsOncePerPageWithItsNewestEntry() {
    when(repository.following(1, Long.MAX_VALUE, 11))
        .thenReturn(
            List.of(
                new FeedRow(30, 10, REPOSTER, true),
                new FeedRow(20, 20, null, true),
                new FeedRow(10, 10, null, true)));
    when(reader.entries(anyList(), eq(1L))).thenReturn(List.of());
    service.following(1, null, 10);
    verify(reader).entries(List.of(new Entry(10, REPOSTER), new Entry(20, null)), 1L);
  }

  @Test
  void cursorIsTheTimelineIdOfTheLastRow() {
    when(repository.following(1, 40, 3))
        .thenReturn(
            List.of(
                new FeedRow(30, 5, REPOSTER, true),
                new FeedRow(20, 20, null, true),
                new FeedRow(10, 10, null, true)));
    when(reader.entries(anyList(), eq(1L))).thenReturn(List.of());
    assertThat(service.following(1, 40L, 2).nextCursor()).isEqualTo("20");
  }

  @Test
  void hiddenRowsAreLeftOutButStillMoveTheCursor() {
    when(repository.following(1, Long.MAX_VALUE, 3))
        .thenReturn(
            List.of(
                new FeedRow(30, 5, REPOSTER, true),
                new FeedRow(20, 6, REPOSTER, false),
                new FeedRow(10, 10, null, true)));
    when(reader.entries(anyList(), eq(1L))).thenReturn(List.of());
    assertThat(service.following(1, null, 2).nextCursor()).isEqualTo("20");
    verify(reader).entries(List.of(new Entry(5, REPOSTER)), 1L);
  }

  @Test
  void trendingPagesThroughOneSnapshot() {
    when(trending.snapshot()).thenReturn(new TrendingSnapshot(List.of(5L, 4L, 3L, 2L, 1L)));
    when(queries.filterVisible(any(), any())).thenAnswer(call -> call.getArgument(0));
    when(reader.byIds(anyList(), any())).thenReturn(List.of());
    assertThat(service.trending(null, null, 2).nextCursor()).isEqualTo("2");
    assertThat(service.trending(null, 2L, 2).nextCursor()).isEqualTo("4");
    assertThat(service.trending(null, 4L, 2).nextCursor()).isNull();
    verify(reader).byIds(List.of(5L, 4L), null);
    verify(reader).byIds(List.of(1L), null);
  }

  @Test
  void trendingCursorOutsideTheSnapshotGivesAnEmptyPage() {
    when(trending.snapshot()).thenReturn(new TrendingSnapshot(List.of(5L)));
    when(queries.filterVisible(any(), any())).thenReturn(List.of());
    when(reader.byIds(anyList(), any())).thenReturn(List.of());
    assertThat(service.trending(null, 99_999L, 20).items()).isEmpty();
    assertThat(service.trending(null, -3L, 20).nextCursor()).isNull();
    verify(repository, org.mockito.Mockito.never()).latest(anyLong(), anyLong(), eq(20));
  }
}
