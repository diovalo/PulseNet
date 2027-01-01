package com.pulsenet.moderation;

import com.pulsenet.user.UserOrigin;
import com.pulsenet.user.UserStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;

public final class ModerationDtos {

  private static final String TOO_LONG = "Use at most 500 characters";

  private ModerationDtos() {}

  public record ReportRequest(
      @NotNull(message = "Choose a reason") ReportReason reason,
      @Size(max = 500, message = TOO_LONG) String details) {
    public ReportRequest {
      details = details == null ? "" : details.strip();
    }
  }

  public enum Decision {
    DISMISS,
    REMOVE_POST,
    SUSPEND_USER
  }

  public record ResolveRequest(
      @NotNull(message = "Choose a decision") Decision decision,
      @Size(max = 500, message = TOO_LONG) String note) {
    public ResolveRequest {
      note = note == null ? "" : note.strip();
    }
  }

  public record NoteRequest(@Size(max = 500, message = TOO_LONG) String note) {
    public NoteRequest {
      note = note == null ? "" : note.strip();
    }
  }

  public record ReportView(
      long id,
      ReportReason reason,
      String details,
      ReportStatus status,
      Instant createdAt,
      String reporter,
      long reportedUserId,
      String reportedUser,
      Long postId,
      String postContent,
      boolean postDeleted,
      String resolvedBy,
      Instant resolvedAt) {}

  public record AuditView(
      long id,
      ModerationActionType action,
      String moderator,
      String targetUser,
      Long targetPostId,
      Long reportId,
      String note,
      Instant createdAt) {}

  public record AdminUserView(
      long id,
      String username,
      String displayName,
      String email,
      UserStatus status,
      UserOrigin origin,
      boolean admin,
      int postCount,
      int followerCount,
      Instant createdAt) {}
}
