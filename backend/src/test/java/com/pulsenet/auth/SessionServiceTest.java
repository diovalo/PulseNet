package com.pulsenet.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pulsenet.auth.SessionService.IssuedTokens;
import com.pulsenet.config.PulseNetProperties;
import com.pulsenet.exception.ApiException;
import com.pulsenet.security.TokenService;
import com.pulsenet.user.User;
import com.pulsenet.user.UserRepository;
import com.pulsenet.user.UserStatus;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class SessionServiceTest {

  private static final Instant NOW = Instant.parse("2026-06-01T10:00:00Z");
  private static final ClientInfo CLIENT = new ClientInfo("JUnit", "127.0.0.1");
  private static final String TOKEN = "refresh-token";

  @Mock RefreshSessionRepository sessions;
  @Mock UserRepository users;
  @Mock TokenService tokens;
  @Mock SessionMapper mapper;
  @Mock Clock clock;
  @Mock User user;

  private SessionService service;
  private RefreshSession session;

  @BeforeEach
  void setUp() {
    PulseNetProperties.Security security =
        new PulseNetProperties.Security(
            "",
            "pulsenet",
            Duration.ofMinutes(15),
            Duration.ofDays(14),
            Duration.ofSeconds(10),
            false,
            List.of());
    PulseNetProperties properties = mock(PulseNetProperties.class);
    when(properties.security()).thenReturn(security);
    service = new SessionService(sessions, users, tokens, mapper, properties, clock);
    session =
        new RefreshSession(
            1L, UUID.randomUUID(), TokenService.hash(TOKEN), CLIENT, NOW, NOW.plusSeconds(3600));
    at(NOW);
    lenient()
        .when(sessions.findByTokenHash(TokenService.hash(TOKEN)))
        .thenReturn(Optional.of(session));
    lenient().when(users.findWithRolesById(1L)).thenReturn(Optional.of(user));
    lenient().when(user.getId()).thenReturn(1L);
    lenient().when(user.roleNames()).thenReturn(Set.of("USER"));
    lenient().when(user.getStatus()).thenReturn(UserStatus.ACTIVE);
    lenient().when(tokens.newRefreshToken()).thenReturn("next-token");
    lenient()
        .when(tokens.issueAccessToken(anyLong(), any(), any()))
        .thenReturn(new TokenService.AccessToken("jwt", NOW));
  }

  private void at(Instant instant) {
    lenient().when(clock.instant()).thenReturn(instant);
  }

  private void assertRejected() {
    assertThatThrownBy(() -> service.rotate(TOKEN, CLIENT))
        .isInstanceOfSatisfying(
            ApiException.class, e -> assertThat(e.code()).isEqualTo("SESSION_EXPIRED"));
    verify(sessions, never()).save(any());
  }

  @Test
  void rotationIssuesANewTokenInTheSameFamily() {
    IssuedTokens issued = service.rotate(TOKEN, CLIENT);
    assertThat(issued.refreshToken()).isEqualTo("next-token");
    assertThat(session.getRotatedAt()).isEqualTo(NOW);
    ArgumentCaptor<RefreshSession> stored = ArgumentCaptor.forClass(RefreshSession.class);
    verify(sessions).save(stored.capture());
    assertThat(stored.getValue().getFamilyId()).isEqualTo(session.getFamilyId());
  }

  @Test
  void immediateSecondUseIsTreatedAsARace() {
    service.rotate(TOKEN, CLIENT);
    at(NOW.plusSeconds(9));
    service.rotate(TOKEN, CLIENT);
    verify(sessions, never()).revokeFamily(any(), any(), any());
  }

  @Test
  void lateReuseRevokesTheWholeFamily() {
    session.markRotated(NOW);
    Instant later = NOW.plusSeconds(11);
    at(later);
    assertRejected();
    verify(sessions).revokeFamily(1L, session.getFamilyId(), later);
  }

  @Test
  void expiredTokenIsRejected() {
    at(NOW.plusSeconds(3600));
    assertRejected();
  }

  @Test
  void unknownTokenIsRejected() {
    when(sessions.findByTokenHash(any())).thenReturn(Optional.empty());
    assertRejected();
  }

  @Test
  void suspendedUserCannotRefresh() {
    when(user.getStatus()).thenReturn(UserStatus.SUSPENDED);
    assertRejected();
  }

  @Test
  void tokensAreNeverPrinted() {
    assertThat(service.open(user, CLIENT).toString()).doesNotContain("next-token", "jwt");
  }

  @Test
  void overlongUserAgentIsCut() {
    assertThat(new ClientInfo("x".repeat(400), null).userAgent()).hasSize(255);
  }
}
