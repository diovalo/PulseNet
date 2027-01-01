package com.pulsenet.notification;

import com.pulsenet.common.web.CursorPage;
import com.pulsenet.notification.NotificationPreferences.PreferencesDto;
import com.pulsenet.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/notifications")
@Tag(name = "Notifications")
public class NotificationController {

  private final NotificationService notifications;
  private final CurrentUser currentUser;

  public NotificationController(NotificationService notifications, CurrentUser currentUser) {
    this.notifications = notifications;
    this.currentUser = currentUser;
  }

  @Operation(summary = "Own notifications, newest first")
  @GetMapping
  public CursorPage<NotificationResponse> list(
      @RequestParam(required = false) Long cursor,
      @RequestParam(defaultValue = "20") @Min(1) @Max(CursorPage.MAX_LIMIT) int limit) {
    return notifications.list(currentUser.id(), cursor, limit);
  }

  @Operation(summary = "Number of unread notifications")
  @GetMapping("/unread-count")
  public UnreadCount unreadCount() {
    return new UnreadCount(notifications.unreadCount(currentUser.id()));
  }

  @Operation(summary = "Mark one notification as read")
  @PatchMapping("/{id}/read")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void markRead(@PathVariable long id) {
    notifications.markRead(currentUser.id(), id);
  }

  @Operation(summary = "Mark all notifications as read")
  @PostMapping("/read-all")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void markAllRead() {
    notifications.markAllRead(currentUser.id());
  }

  @Operation(summary = "Which events create notifications")
  @GetMapping("/preferences")
  public PreferencesDto preferences() {
    return notifications.preferences(currentUser.id());
  }

  @Operation(summary = "Change notification preferences")
  @PutMapping("/preferences")
  public PreferencesDto updatePreferences(@RequestBody PreferencesDto body) {
    return notifications.updatePreferences(currentUser.id(), body);
  }

  public record UnreadCount(long count) {}
}
