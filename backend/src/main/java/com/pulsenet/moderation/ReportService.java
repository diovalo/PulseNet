package com.pulsenet.moderation;

import com.pulsenet.exception.ApiException;
import com.pulsenet.moderation.ModerationDtos.ReportRequest;
import com.pulsenet.post.PostRef;
import com.pulsenet.post.PostService;
import com.pulsenet.user.UserRepository;
import com.pulsenet.user.UserStatus;
import java.time.Clock;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Lets members report content. Repeating an open report is accepted without a second entry. */
@Service
public class ReportService {

  private final ReportRepository reports;
  private final PostService posts;
  private final UserRepository users;
  private final Clock clock;

  public ReportService(
      ReportRepository reports, PostService posts, UserRepository users, Clock clock) {
    this.reports = reports;
    this.posts = posts;
    this.users = users;
    this.clock = clock;
  }

  @Transactional
  public void reportPost(long reporterId, long postId, ReportRequest request) {
    PostRef post = posts.requireVisible(postId, reporterId);
    save(reporterId, postId, post.authorId(), request);
  }

  @Transactional
  public void reportUser(long reporterId, long userId, ReportRequest request) {
    if (users.findStatus(userId).orElse(UserStatus.DEACTIVATED) != UserStatus.ACTIVE) {
      throw ApiException.notFound("User");
    }
    save(reporterId, null, userId, request);
  }

  private void save(long reporterId, Long postId, long reportedUserId, ReportRequest request) {
    if (reporterId == reportedUserId) {
      throw ApiException.badRequest("SELF_REFERENCE", "You cannot report yourself.");
    }
    boolean alreadyOpen =
        reports.existsByReporterIdAndReportedUserIdAndPostIdAndStatus(
            reporterId, reportedUserId, postId, ReportStatus.OPEN);
    if (!alreadyOpen) {
      reports.save(
          new Report(
              reporterId,
              postId,
              reportedUserId,
              request.reason(),
              request.details(),
              clock.instant()));
    }
  }
}
