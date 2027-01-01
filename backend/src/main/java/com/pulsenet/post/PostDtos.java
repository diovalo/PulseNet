package com.pulsenet.post;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

public final class PostDtos {

  private static final String TOO_LONG = "Use at most 500 characters";

  private PostDtos() {}

  public record CreatePostRequest(
      @Schema(example = "Shipped my first #java service today. Thanks @demo for the review!")
          @Size(max = PostText.MAX_LENGTH, message = TOO_LONG)
          String content,
      @Schema(description = "Id of the post to quote", nullable = true) Long quoteOfId,
      @Size(max = 4, message = "Attach at most 4 images") List<@Valid Attachment> media) {

    public CreatePostRequest {
      content = content == null ? "" : content.strip();
      media = media == null ? List.of() : List.copyOf(media);
    }
  }

  public record CreateReplyRequest(
      @Size(max = PostText.MAX_LENGTH, message = TOO_LONG) String content,
      @Size(max = 4, message = "Attach at most 4 images") List<@Valid Attachment> media) {

    public CreateReplyRequest {
      content = content == null ? "" : content.strip();
      media = media == null ? List.of() : List.copyOf(media);
    }
  }

  public record EditPostRequest(
      @NotBlank(message = "Write something") @Size(max = PostText.MAX_LENGTH, message = TOO_LONG)
          String content) {

    public EditPostRequest {
      content = content == null ? null : content.strip();
    }
  }

  public record Attachment(
      @NotNull UUID mediaId,
      @Schema(description = "Description for screen readers") @Size(max = 300) String altText) {

    public Attachment {
      altText = altText == null ? "" : altText.strip();
    }
  }
}
