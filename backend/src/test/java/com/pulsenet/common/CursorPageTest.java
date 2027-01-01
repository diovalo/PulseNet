package com.pulsenet.common;

import static org.assertj.core.api.Assertions.assertThat;

import com.pulsenet.common.web.CursorPage;
import java.util.List;
import org.junit.jupiter.api.Test;

class CursorPageTest {

  @Test
  void extraRowIsCutOffAndProvesThereIsMore() {
    CursorPage<Long> page = CursorPage.of(List.of(9L, 8L, 7L), 2, Long::longValue);
    assertThat(page.items()).containsExactly(9L, 8L);
    assertThat(page.nextCursor()).isEqualTo("8");
  }

  @Test
  void exactlyFullPageIsTheLastOne() {
    assertThat(CursorPage.of(List.of(9L, 8L), 2, Long::longValue).nextCursor()).isNull();
  }

  @Test
  void emptyPage() {
    CursorPage<Long> page = CursorPage.of(List.of(), 2, Long::longValue);
    assertThat(page.items()).isEmpty();
    assertThat(page.nextCursor()).isNull();
  }
}
