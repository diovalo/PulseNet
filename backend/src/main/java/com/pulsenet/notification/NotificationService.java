package com.pulsenet.notification;

import com.pulsenet.common.web.CursorPage;
import com.pulsenet.exception.ApiException;
import com.pulsenet.notification.NotificationPreferences.PreferencesDto;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class NotificationService {

  private final NotificationRepository repository;
  private final NotificationPreferencesRepository preferences;

  public NotificationService(
      NotificationRepository repository, NotificationPreferencesRepository preferences) {
    this.repository = repository;
    this.preferences = preferences;
  }

  public CursorPage<NotificationResponse> list(long userId, Long cursor, int limit) {
    return CursorPage.of(
        repository.page(userId, cursor == null ? Long.MAX_VALUE : cursor, limit + 1),
        limit,
        NotificationResponse::id);
  }

  public long unreadCount(long userId) {
    return repository.countUnread(userId);
  }

  @Transactional
  public void markRead(long userId, long notificationId) {
    if (!repository.markRead(userId, notificationId)) {
      throw ApiException.notFound("Notification");
    }
  }

  @Transactional
  public void markAllRead(long userId) {
    repository.markAllRead(userId);
  }

  @Transactional(readOnly = true)
  public PreferencesDto preferences(long userId) {
    return find(userId).toDto();
  }

  @Transactional
  public PreferencesDto updatePreferences(long userId, PreferencesDto dto) {
    NotificationPreferences entity = find(userId);
    entity.apply(dto);
    return preferences.save(entity).toDto();
  }

  private NotificationPreferences find(long userId) {
    return preferences.findById(userId).orElseGet(() -> new NotificationPreferences(userId));
  }
}
