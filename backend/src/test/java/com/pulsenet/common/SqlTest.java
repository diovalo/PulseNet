package com.pulsenet.common;

import static org.assertj.core.api.Assertions.assertThat;

import com.pulsenet.common.sql.Sql;
import org.junit.jupiter.api.Test;

class SqlTest {

  @Test
  void likeWildcardsAreTakenLiterally() {
    assertThat(Sql.escapeLike("50%_a\\b")).isEqualTo("50\\%\\_a\\\\b");
  }

  @Test
  void anonymousViewerMatchesNoUser() {
    assertThat(Sql.viewer(null)).isNegative();
    assertThat(Sql.viewer(5L)).isEqualTo(5);
  }
}
