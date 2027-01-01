package com.pulsenet.post;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class PostTextTest {

  @Test
  void extractsTagsInOrderLowerCasedAndWithoutRepeats() {
    assertThat(PostText.hashtags("#Java and #spring, again #JAVA! #Größe"))
        .containsExactly("java", "spring", "größe");
  }

  @ParameterizedTest
  @ValueSource(
      strings = {"#1", "#2026", "a#b", "https://x.org/#top", "&#39;", "##double", "# space", "#"})
  void ignoresThingsThatOnlyLookLikeTags(String content) {
    assertThat(PostText.hashtags(content)).isEmpty();
  }

  @Test
  void ignoresTagsAboveTheLengthLimitInsteadOfCuttingThem() {
    assertThat(PostText.hashtags("#" + "a".repeat(51))).isEmpty();
    assertThat(PostText.hashtags("#" + "a".repeat(50))).hasSize(1);
  }

  @Test
  void limitsTheNumberOfTagsAndMentions() {
    StringBuilder text = new StringBuilder();
    for (int i = 0; i < 20; i++) {
      text.append("#tag").append(i).append(" @user").append(i).append(' ');
    }
    assertThat(PostText.hashtags(text.toString())).hasSize(PostText.MAX_TAGS);
    assertThat(PostText.mentions(text.toString())).hasSize(PostText.MAX_MENTIONS);
  }

  @ParameterizedTest
  @CsvSource({"Hi @Lena_B!, lena_b", "(@tim), tim", "@abc, abc"})
  void extractsMentions(String content, String expected) {
    assertThat(PostText.mentions(content)).containsExactly(expected);
  }

  @ParameterizedTest
  @ValueSource(strings = {"mail me@example.org", "@ab", "@@double", "a.@name"})
  void ignoresMailAddressesAndTooShortNames(String content) {
    assertThat(PostText.mentions(content)).isEmpty();
  }
}
