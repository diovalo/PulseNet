package com.pulsenet.common.web;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.util.function.Function;
import java.util.function.ToLongFunction;

/** One page of a keyset-paginated list. */
public record CursorPage<T>(
    List<T> items,
    @Schema(
            description = "Pass back as `cursor` to get the next page; null on the last page",
            example = "104233",
            nullable = true)
        String nextCursor) {

  public static final int DEFAULT_LIMIT = 20;
  public static final int MAX_LIMIT = 50;

  /**
   * Builds a page from {@code limit + 1} fetched rows. The extra row only proves that another page
   * exists, which avoids a COUNT query.
   */
  public static <R> CursorPage<R> of(List<R> rows, int limit, ToLongFunction<R> cursorOf) {
    if (rows.size() <= limit) {
      return new CursorPage<>(List.copyOf(rows), null);
    }
    List<R> page = List.copyOf(rows.subList(0, limit));
    return new CursorPage<>(page, Long.toString(cursorOf.applyAsLong(page.getLast())));
  }

  public <S> CursorPage<S> withItems(List<S> mapped) {
    return new CursorPage<>(mapped, nextCursor);
  }

  public <S> CursorPage<S> map(Function<T, S> mapper) {
    return new CursorPage<>(items.stream().map(mapper).toList(), nextCursor);
  }
}
