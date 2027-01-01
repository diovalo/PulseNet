package com.pulsenet.moderation;

import com.pulsenet.analytics.PlatformStats;
import com.pulsenet.analytics.PlatformStatsService;
import com.pulsenet.common.web.CursorPage;
import com.pulsenet.moderation.ModerationDtos.AdminUserView;
import com.pulsenet.moderation.ModerationDtos.AuditView;
import com.pulsenet.moderation.ModerationDtos.NoteRequest;
import com.pulsenet.moderation.ModerationDtos.ReportView;
import com.pulsenet.moderation.ModerationDtos.ResolveRequest;
import com.pulsenet.security.CurrentUser;
import com.pulsenet.user.UserStatus;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Guarded twice: by the URL rule in SecurityConfig and by the annotation below. */
@RestController
@RequestMapping("/api/v1/admin")
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Administration")
public class AdminController {

  private final ModerationService moderation;
  private final PlatformStatsService stats;
  private final CurrentUser currentUser;

  public AdminController(
      ModerationService moderation, PlatformStatsService stats, CurrentUser currentUser) {
    this.moderation = moderation;
    this.stats = stats;
    this.currentUser = currentUser;
  }

  @Operation(summary = "Platform statistics; seeded and registered users are counted separately")
  @GetMapping("/stats")
  public PlatformStats stats() {
    return stats.current();
  }

  @Operation(summary = "User management list")
  @GetMapping("/users")
  public CursorPage<AdminUserView> users(
      @RequestParam(required = false) @Size(max = 80) String q,
      @RequestParam(required = false) UserStatus status,
      @RequestParam(required = false) Long cursor,
      @RequestParam(defaultValue = "20") @Min(1) @Max(CursorPage.MAX_LIMIT) int limit) {
    return moderation.users(q, status, cursor, limit);
  }

  @Operation(summary = "Suspend an account and end its sessions")
  @PostMapping("/users/{id}/suspend")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void suspend(@PathVariable long id, @Valid @RequestBody NoteRequest body) {
    moderation.suspend(currentUser.id(), id, null, body.note());
  }

  @Operation(summary = "Lift a suspension")
  @PostMapping("/users/{id}/reinstate")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void reinstate(@PathVariable long id, @Valid @RequestBody NoteRequest body) {
    moderation.reinstate(currentUser.id(), id, body.note());
  }

  @Operation(summary = "Report queue")
  @GetMapping("/reports")
  public CursorPage<ReportView> reports(
      @RequestParam(defaultValue = "OPEN") ReportStatus status,
      @RequestParam(required = false) Long cursor,
      @RequestParam(defaultValue = "20") @Min(1) @Max(CursorPage.MAX_LIMIT) int limit) {
    return moderation.reports(status, cursor, limit);
  }

  @Operation(summary = "Decide a report: dismiss it, remove the post or suspend the account")
  @PostMapping("/reports/{id}/resolve")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void resolve(@PathVariable long id, @Valid @RequestBody ResolveRequest body) {
    moderation.resolve(currentUser.id(), id, body);
  }

  @Operation(summary = "Remove any post")
  @DeleteMapping("/posts/{id}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void removePost(
      @PathVariable long id, @RequestParam(defaultValue = "") @Size(max = 500) String note) {
    moderation.removePost(currentUser.id(), id, null, note);
  }

  @Operation(summary = "Append-only moderation history")
  @GetMapping("/audit")
  public CursorPage<AuditView> audit(
      @RequestParam(required = false) Long cursor,
      @RequestParam(defaultValue = "20") @Min(1) @Max(CursorPage.MAX_LIMIT) int limit) {
    return moderation.audit(cursor, limit);
  }
}
