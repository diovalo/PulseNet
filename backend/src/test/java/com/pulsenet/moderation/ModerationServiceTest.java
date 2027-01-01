package com.pulsenet.moderation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pulsenet.auth.SessionService;
import com.pulsenet.exception.ApiException;
import com.pulsenet.moderation.ModerationDtos.Decision;
import com.pulsenet.moderation.ModerationDtos.ResolveRequest;
import com.pulsenet.post.PostRemoval;
import com.pulsenet.post.PostRepository;
import com.pulsenet.user.AccountStatusService;
import com.pulsenet.user.User;
import com.pulsenet.user.UserRepository;
import com.pulsenet.user.UserStatus;
import java.time.Clock;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ModerationServiceTest {

  @Mock ReportRepository reports;
  @Mock ModerationActionRepository actions;
  @Mock ModerationQueries queries;
  @Mock UserRepository users;
  @Mock PostRepository posts;
  @Mock PostRemoval removal;
  @Mock AccountStatusService accountStatus;
  @Mock SessionService sessions;

  private ModerationService service;

  @BeforeEach
  void setUp() {
    service =
        new ModerationService(
            reports,
            actions,
            queries,
            users,
            posts,
            removal,
            accountStatus,
            sessions,
            Clock.systemUTC());
  }

  private User user(boolean admin, UserStatus status) {
    User user = mock(User.class);
    org.mockito.Mockito.lenient().when(user.isAdmin()).thenReturn(admin);
    org.mockito.Mockito.lenient().when(user.getStatus()).thenReturn(status);
    when(users.findWithRolesById(2L)).thenReturn(Optional.of(user));
    return user;
  }

  @Test
  void suspensionLogsOutInvalidatesAndAudits() {
    User user = user(false, UserStatus.ACTIVE);
    service.suspend(1, 2, null, "spam");
    verify(user).changeStatus(org.mockito.ArgumentMatchers.eq(UserStatus.SUSPENDED), any());
    verify(sessions).revokeAll(2);
    verify(accountStatus).changed(user);
    verify(actions).save(any());
  }

  @Test
  void administratorsAreProtected() {
    user(true, UserStatus.ACTIVE);
    assertThatThrownBy(() -> service.suspend(1, 2, null, "")).isInstanceOf(ApiException.class);
    verify(actions, never()).save(any());
  }

  @Test
  void repeatedSuspensionIsNotAuditedTwice() {
    user(false, UserStatus.SUSPENDED);
    service.suspend(1, 2, null, "");
    verify(actions, never()).save(any());
  }

  @Test
  void onlySuspendedAccountsCanBeReinstated() {
    user(false, UserStatus.DEACTIVATED);
    assertThatThrownBy(() -> service.reinstate(1, 2, "")).isInstanceOf(ApiException.class);
  }

  @Test
  void resolvedReportCannotBeDecidedAgain() {
    Report report = mock(Report.class);
    when(report.getStatus()).thenReturn(ReportStatus.DISMISSED);
    when(reports.findForUpdate(9L)).thenReturn(Optional.of(report));
    assertThatThrownBy(() -> service.resolve(1, 9, new ResolveRequest(Decision.DISMISS, "")))
        .isInstanceOfSatisfying(
            ApiException.class, e -> assertThat(e.code()).isEqualTo("ALREADY_RESOLVED"));
  }

  @Test
  void accountReportHasNoPostToRemove() {
    Report report = mock(Report.class);
    when(report.getStatus()).thenReturn(ReportStatus.OPEN);
    when(report.getPostId()).thenReturn(null); // a mock would return 0 by default
    when(reports.findForUpdate(9L)).thenReturn(Optional.of(report));
    assertThatThrownBy(() -> service.resolve(1, 9, new ResolveRequest(Decision.REMOVE_POST, "")))
        .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.code()).isEqualTo("NO_POST"));
  }
}
