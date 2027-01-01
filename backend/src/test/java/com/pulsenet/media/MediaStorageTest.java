package com.pulsenet.media;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.pulsenet.config.PulseNetProperties;
import java.io.IOException;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class MediaStorageTest {

  private static final String KEY = "ab/ab345678-1234-1234-1234-123456789012.png";

  @TempDir Path directory;
  private MediaStorage storage;

  @BeforeEach
  void setUp() {
    PulseNetProperties properties = mock(PulseNetProperties.class);
    when(properties.media()).thenReturn(new PulseNetProperties.Media(directory, 1, 1));
    storage = new MediaStorage(properties);
  }

  @Test
  void writesReadsAndDeletes() throws IOException {
    storage.write(KEY, new byte[] {1, 2, 3});
    assertThat(storage.read(KEY).getContentAsByteArray()).containsExactly(1, 2, 3);
    storage.delete(KEY);
    assertThat(storage.read(KEY).exists()).isFalse();
    storage.delete(KEY); // deleting twice is fine
  }

  @ParameterizedTest
  @ValueSource(strings = {"../../etc/passwd", "ab/../../x.png", "/etc/passwd", "ab/evil.sh", ""})
  void refusesPathsItDidNotGenerate(String key) {
    assertThatThrownBy(() -> storage.read(key)).isInstanceOf(IllegalArgumentException.class);
  }
}
