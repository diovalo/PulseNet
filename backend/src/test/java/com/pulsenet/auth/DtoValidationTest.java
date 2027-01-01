package com.pulsenet.auth;

import static org.assertj.core.api.Assertions.assertThat;

import com.pulsenet.auth.AuthDtos.LoginRequest;
import com.pulsenet.auth.AuthDtos.RegisterRequest;
import com.pulsenet.post.PostDtos.CreatePostRequest;
import com.pulsenet.post.PostDtos.EditPostRequest;
import com.pulsenet.profile.ProfileDtos.UpdateProfileRequest;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class DtoValidationTest {

  private static final Validator VALIDATOR =
      Validation.buildDefaultValidatorFactory().getValidator();

  private static List<String> invalidFields(Object dto) {
    return VALIDATOR.validate(dto).stream()
        .map(v -> v.getPropertyPath().toString())
        .distinct()
        .sorted()
        .toList();
  }

  @Test
  void registrationIsNormalisedAndValid() {
    RegisterRequest request =
        new RegisterRequest(" Lena_B ", " Lena@Example.ORG ", " Lena ", "long-enough-1");
    assertThat(request.username()).isEqualTo("lena_b");
    assertThat(request.email()).isEqualTo("lena@example.org");
    assertThat(request.displayName()).isEqualTo("Lena");
    assertThat(invalidFields(request)).isEmpty();
  }

  @ParameterizedTest
  @ValueSource(strings = {"ab", "with space", "ümlaut", "a-b-c", "x123456789012345678901234567890"})
  void rejectsBadUsernames(String username) {
    assertThat(invalidFields(new RegisterRequest(username, "a@b.de", "A", "long-enough-1")))
        .containsExactly("username");
  }

  @Test
  void rejectsShortPasswordBadMailAndMissingName() {
    assertThat(invalidFields(new RegisterRequest("abc", "nope", "  ", "short")))
        .containsExactly("displayName", "email", "password");
  }

  @Test
  void passwordMayNotExceedTheBcryptLimit() {
    assertThat(invalidFields(new RegisterRequest("abc", "a@b.de", "A", "x".repeat(73))))
        .containsExactly("password");
  }

  @Test
  void secretsNeverAppearInToString() {
    assertThat(new RegisterRequest("abc", "a@b.de", "A", "s3cret-value").toString())
        .doesNotContain("s3cret-value");
    assertThat(new LoginRequest("abc", "s3cret-value").toString()).doesNotContain("s3cret-value");
  }

  @Test
  void postLengthLimit() {
    assertThat(invalidFields(new CreatePostRequest("x".repeat(500), null, null))).isEmpty();
    assertThat(invalidFields(new CreatePostRequest("x".repeat(501), null, null)))
        .containsExactly("content");
    assertThat(invalidFields(new EditPostRequest("   "))).containsExactly("content");
  }

  @ParameterizedTest
  @CsvSource({
    "https://example.org/a?b=c, true",
    "http://example.org, true",
    "'', true",
    "javascript:alert(1), false",
    "example.org, false",
    "https://exa mple.org, false"
  })
  void websiteMustBeAHttpUrl(String website, boolean valid) {
    assertThat(invalidFields(new UpdateProfileRequest("A", null, null, website)).isEmpty())
        .isEqualTo(valid);
  }
}
