package com.pulsenet.auth;

import com.pulsenet.config.PulseNetProperties;
import com.pulsenet.exception.ApiException;
import com.pulsenet.security.TokenService;
import com.pulsenet.security.TokenService.AccessToken;
import com.pulsenet.user.User;
import com.pulsenet.user.UserRepository;
import com.pulsenet.user.UserStatus;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Owns the life cycle of refresh tokens: issue, rotate, detect reuse, revoke. */
@Service
public class SessionService {

  private static final Logger log = LoggerFactory.getLogger(SessionService.class);
  private static final Duration EXPIRED_RETENTION = Duration.ofDays(7);

  private final RefreshSessionRepository sessions;
  private final UserRepository users;
  private final TokenService tokens;
  private final SessionMapper mapper;
  private final PulseNetProperties.Security settings;
  private final Clock clock;

  public SessionService(
      RefreshSessionRepository sessions,
      UserRepository users,
      TokenService tokens,
      SessionMapper mapper,
      PulseNetProperties properties,
      Clock clock) {
    this.sessions = sessions;
    this.users = users;
    this.tokens = tokens;
    this.mapper = mapper;
    this.settings = properties.security();
    this.clock = clock;
  }

  @Transactional
  public IssuedTokens open(User user, ClientInfo client) {
    return issue(user, UUID.randomUUID(), client);
  }

  /**
   * Exchanges a refresh token for a new pair.
   *
   * <p>A token that was already rotated is either a harmless race (two tabs, a response lost to a
   * page reload) or a stolen copy. Within a short grace period it is treated as a race; afterwards
   * the whole family is revoked, which signs out both the thief and the victim. That revocation has
   * to survive the exception, hence {@code noRollbackFor}.
   */
  @Transactional(noRollbackFor = ApiException.class)
  public IssuedTokens rotate(String refreshToken, ClientInfo client) {
    Instant now = clock.instant();
    RefreshSession session =
        sessions
            .findByTokenHash(TokenService.hash(refreshToken))
            .orElseThrow(SessionService::invalid);
    if (session.getRevokedAt() != null || session.isExpired(now)) {
      throw invalid();
    }
    Instant rotatedAt = session.getRotatedAt();
    if (rotatedAt != null && now.isAfter(rotatedAt.plus(settings.refreshReuseGrace()))) {
      log.warn("Refresh token reuse: revoking session family of user {}", session.getUserId());
      sessions.revokeFamily(session.getUserId(), session.getFamilyId(), now);
      throw invalid();
    }
    User user =
        users
            .findWithRolesById(session.getUserId())
            .filter(u -> u.getStatus() == UserStatus.ACTIVE)
            .orElseThrow(SessionService::invalid);
    session.markRotated(now);
    return issue(user, session.getFamilyId(), client);
  }

  /** Signing out with an unknown or expired token is not an error: the goal is already reached. */
  @Transactional
  public void close(String refreshToken) {
    sessions
        .findByTokenHash(TokenService.hash(refreshToken))
        .ifPresent(s -> sessions.revokeFamily(s.getUserId(), s.getFamilyId(), clock.instant()));
  }

  @Transactional(readOnly = true)
  public List<SessionResponse> list(long userId, String currentFamily) {
    Set<UUID> seen = new HashSet<>();
    return sessions.findLive(userId, clock.instant()).stream()
        .filter(session -> seen.add(session.getFamilyId()))
        .map(s -> mapper.toResponse(s, s.getFamilyId().toString().equals(currentFamily)))
        .toList();
  }

  @Transactional
  public void revoke(long userId, UUID familyId) {
    if (sessions.revokeFamily(userId, familyId, clock.instant()) == 0) {
      throw ApiException.notFound("Session");
    }
  }

  @Transactional
  public void revokeAll(long userId) {
    sessions.revokeAll(userId, clock.instant());
  }

  @Transactional
  public void revokeOthers(long userId, UUID keepFamily) {
    sessions.revokeOthers(userId, keepFamily, clock.instant());
  }

  @Scheduled(cron = "0 15 3 * * *")
  @Transactional
  public void deleteExpired() {
    int deleted = sessions.deleteExpired(clock.instant().minus(EXPIRED_RETENTION));
    log.info("Deleted {} expired refresh sessions", deleted);
  }

  private IssuedTokens issue(User user, UUID family, ClientInfo client) {
    Instant now = clock.instant();
    String refreshToken = tokens.newRefreshToken();
    sessions.save(
        new RefreshSession(
            user.getId(),
            family,
            TokenService.hash(refreshToken),
            client,
            now,
            now.plus(settings.refreshTokenTtl())));
    AccessToken access = tokens.issueAccessToken(user.getId(), user.roleNames(), family);
    return new IssuedTokens(user.getId(), access, refreshToken);
  }

  private static ApiException invalid() {
    return ApiException.unauthorized("SESSION_EXPIRED", "Your session has ended. Sign in again.");
  }

  /** Overrides toString so that tokens cannot end up in a log line. */
  public record IssuedTokens(long userId, AccessToken access, String refreshToken) {
    @Override
    public String toString() {
      return "IssuedTokens[redacted]";
    }
  }
}
