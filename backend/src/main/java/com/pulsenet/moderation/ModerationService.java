package com.pulsenet.moderation;

import com.pulsenet.auth.SessionService;
import com.pulsenet.common.web.CursorPage;
import com.pulsenet.exception.ApiException;
import com.pulsenet.moderation.ModerationDtos.AdminUserView;
import com.pulsenet.moderation.ModerationDtos.AuditView;
import com.pulsenet.moderation.ModerationDtos.Decision;
import com.pulsenet.moderation.ModerationDtos.ReportView;
import com.pulsenet.moderation.ModerationDtos.ResolveRequest;
import com.pulsenet.post.Post;
import com.pulsenet.post.PostRef;
import com.pulsenet.post.PostRemoval;
import com.pulsenet.post.PostRepository;
import com.pulsenet.user.AccountStatusService;
import com.pulsenet.user.User;
import com.pulsenet.user.UserRepository;
import com.pulsenet.user.UserStatus;
import java.time.Clock;
import java.util.Locale;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Moderator decisions. Every change writes its audit entry in the same transaction. */
@Service
public class ModerationService {

  private final ReportRepository reports;
  private final ModerationActionRepository actions;
  private final ModerationQueries queries;
  private final UserRepository users;
  private final PostRepository posts;
  private final PostRemoval postRemoval;
  private final AccountStatusService accountStatus;
  private final SessionService sessions;
  private final Clock clock;

  public ModerationService(
      ReportRepository reports,
      ModerationActionRepository actions,
      ModerationQueries queries,
      UserRepository users,
      PostRepository posts,
      PostRemoval postRemoval,
      AccountStatusService accountStatus,
      SessionService sessions,
      Clock clock) {
    this.reports = reports;
    this.actions = actions;
    this.queries = queries;
    this.users = users;
    this.posts = posts;
    this.postRemoval = postRemoval;
    this.accountStatus = accountStatus;
    this.sessions = sessions;
    this.clock = clock;
  }

  public CursorPage<ReportView> reports(ReportStatus status, Long cursor, int limit) {
    return CursorPage.of(queries.reports(status, from(cursor), limit + 1), limit, ReportView::id);
  }

  public CursorPage<AuditView> audit(Long cursor, int limit) {
    return CursorPage.of(queries.audit(from(cursor), limit + 1), limit, AuditView::id);
  }

  public CursorPage<AdminUserView> users(String term, UserStatus status, Long cursor, int limit) {
    String normalised = term == null ? "" : term.strip().toLowerCase(Locale.ROOT);
    return CursorPage.of(
        queries.users(normalised, status, from(cursor), limit + 1), limit, AdminUserView::id);
  }

  @Transactional
  public void resolve(long moderatorId, long reportId, ResolveRequest request) {
    Report report =
        reports.findForUpdate(reportId).orElseThrow(() -> ApiException.notFound("Report"));
    if (report.getStatus() != ReportStatus.OPEN) {
      throw ApiException.conflict("ALREADY_RESOLVED", "This report was already resolved.");
    }
    Long postId = report.getPostId();
    long userId = report.getReportedUserId();
    if (request.decision() == Decision.REMOVE_POST && postId == null) {
      throw ApiException.badRequest("NO_POST", "This report is about an account, not a post.");
    }
    switch (request.decision()) {
      case DISMISS -> {
        reports.dismiss(reportId, moderatorId, clock.instant());
        audit(
            moderatorId,
            ModerationActionType.DISMISS_REPORT,
            userId,
            postId,
            reportId,
            request.note());
      }
      case REMOVE_POST -> removePost(moderatorId, postId, reportId, request.note());
      case SUSPEND_USER -> suspend(moderatorId, userId, reportId, request.note());
    }
  }

  @Transactional
  public void removePost(long moderatorId, long postId, Long reportId, String note) {
    PostRef post =
        posts.findById(postId).map(Post::toRef).orElseThrow(() -> ApiException.notFound("Post"));
    if (postRemoval.remove(post)) {
      audit(moderatorId, ModerationActionType.REMOVE_POST, post.authorId(), postId, reportId, note);
    }
    reports.actionAllForPost(postId, moderatorId, clock.instant());
  }

  @Transactional
  public void suspend(long moderatorId, long userId, Long reportId, String note) {
    User user = requireUser(userId);
    if (user.isAdmin()) {
      throw ApiException.forbidden("Administrators cannot be suspended.");
    }
    if (user.getStatus() != UserStatus.SUSPENDED) {
      user.changeStatus(UserStatus.SUSPENDED, clock.instant());
      accountStatus.changed(user);
      audit(moderatorId, ModerationActionType.SUSPEND_USER, userId, null, reportId, note);
      sessions.revokeAll(userId);
    }
    reports.actionAllForUser(userId, moderatorId, clock.instant());
  }

  @Transactional
  public void reinstate(long moderatorId, long userId, String note) {
    User user = requireUser(userId);
    if (user.getStatus() != UserStatus.SUSPENDED) {
      throw ApiException.conflict("NOT_SUSPENDED", "This account is not suspended.");
    }
    user.changeStatus(UserStatus.ACTIVE, clock.instant());
    accountStatus.changed(user);
    audit(moderatorId, ModerationActionType.REINSTATE_USER, userId, null, null, note);
  }

  private User requireUser(long userId) {
    return users.findWithRolesById(userId).orElseThrow(() -> ApiException.notFound("User"));
  }

  private void audit(
      long moderatorId,
      ModerationActionType action,
      long targetUserId,
      Long targetPostId,
      Long reportId,
      String note) {
    actions.save(
        new ModerationAction(
            moderatorId, action, targetUserId, targetPostId, reportId, note, clock.instant()));
  }

  private static long from(Long cursor) {
    return cursor == null ? Long.MAX_VALUE : cursor;
  }
}
