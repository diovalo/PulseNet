package com.pulsenet.auth;

import com.pulsenet.auth.AuthDtos.ChangePasswordRequest;
import com.pulsenet.auth.AuthDtos.CurrentUserResponse;
import com.pulsenet.auth.AuthDtos.DeactivateRequest;
import com.pulsenet.auth.AuthDtos.LoginRequest;
import com.pulsenet.auth.AuthDtos.RegisterRequest;
import com.pulsenet.auth.AuthDtos.TokenResponse;
import com.pulsenet.auth.SessionService.IssuedTokens;
import com.pulsenet.config.PulseNetProperties;
import com.pulsenet.exception.ApiException;
import com.pulsenet.security.CurrentUser;
import com.pulsenet.security.RateLimiter;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "Authentication")
public class AuthController {

  static final String REFRESH_COOKIE = "pulsenet_refresh";
  static final String CLIENT_HEADER = "X-PulseNet-Client";
  private static final String COOKIE_PATH = "/api/v1/auth";

  private final AuthService auth;
  private final SessionService sessions;
  private final CurrentUser currentUser;
  private final RateLimiter rateLimiter;
  private final PulseNetProperties properties;

  public AuthController(
      AuthService auth,
      SessionService sessions,
      CurrentUser currentUser,
      RateLimiter rateLimiter,
      PulseNetProperties properties) {
    this.auth = auth;
    this.sessions = sessions;
    this.currentUser = currentUser;
    this.rateLimiter = rateLimiter;
    this.properties = properties;
  }

  @Operation(summary = "Create an account and sign in")
  @SecurityRequirements
  @PostMapping("/register")
  public ResponseEntity<TokenResponse> register(
      @Valid @RequestBody RegisterRequest body, HttpServletRequest request) {
    rateLimiter.check("register", request.getRemoteAddr(), properties.rateLimit().registrations());
    IssuedTokens issued = auth.registerAndOpenSession(body, clientOf(request));
    return withTokens(HttpStatus.CREATED, issued, auth.currentUser(issued.userId()));
  }

  @Operation(summary = "Sign in with username or e-mail")
  @SecurityRequirements
  @PostMapping("/login")
  public ResponseEntity<TokenResponse> login(
      @Valid @RequestBody LoginRequest body, HttpServletRequest request) {
    rateLimiter.check("login", request.getRemoteAddr(), properties.rateLimit().loginAttempts());
    IssuedTokens issued = auth.login(body, clientOf(request));
    return withTokens(HttpStatus.OK, issued, auth.currentUser(issued.userId()));
  }

  @Operation(summary = "Rotate the refresh token and get a new access token")
  @SecurityRequirements
  @PostMapping("/refresh")
  public ResponseEntity<TokenResponse> refresh(
      @CookieValue(name = REFRESH_COOKIE, required = false) String refreshToken,
      @RequestHeader(name = CLIENT_HEADER, required = false) String client,
      HttpServletRequest request) {
    requireFirstPartyClient(client);
    rateLimiter.check("refresh", request.getRemoteAddr(), properties.rateLimit().refreshes());
    if (refreshToken == null) {
      throw ApiException.unauthorized("SESSION_EXPIRED", "You are not signed in.");
    }
    IssuedTokens issued = sessions.rotate(refreshToken, clientOf(request));
    return withTokens(HttpStatus.OK, issued, auth.currentUser(issued.userId()));
  }

  @Operation(summary = "Sign out: revoke this session and clear the cookie")
  @SecurityRequirements
  @PostMapping("/logout")
  public ResponseEntity<Void> logout(
      @CookieValue(name = REFRESH_COOKIE, required = false) String refreshToken,
      @RequestHeader(name = CLIENT_HEADER, required = false) String client) {
    requireFirstPartyClient(client);
    if (refreshToken != null) {
      sessions.close(refreshToken);
    }
    return cleared();
  }

  @Operation(summary = "The signed-in user")
  @GetMapping("/me")
  public CurrentUserResponse me() {
    return auth.currentUser(currentUser.id());
  }

  @Operation(summary = "Active sessions of the signed-in user")
  @GetMapping("/sessions")
  public List<SessionResponse> sessions() {
    return sessions.list(currentUser.id(), currentUser.sessionFamily());
  }

  @Operation(summary = "Revoke one session")
  @DeleteMapping("/sessions/{id}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void revokeSession(@PathVariable UUID id) {
    sessions.revoke(currentUser.id(), id);
  }

  @Operation(summary = "Change the password and sign out all other sessions")
  @PutMapping("/password")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void changePassword(@Valid @RequestBody ChangePasswordRequest body) {
    auth.changePassword(
        currentUser.id(),
        body.currentPassword(),
        body.newPassword(),
        UUID.fromString(currentUser.sessionFamily()));
  }

  @Operation(summary = "Deactivate the account; signing in again reactivates it")
  @PostMapping("/deactivate")
  public ResponseEntity<Void> deactivate(@Valid @RequestBody DeactivateRequest body) {
    auth.deactivate(currentUser.id(), body.password());
    return cleared();
  }

  /**
   * CSRF defence for cookie-authenticated endpoints. A cross-origin page can only add a custom
   * header after a CORS preflight, which the restricted CORS configuration rejects.
   */
  private static void requireFirstPartyClient(String header) {
    if (header == null || header.isBlank()) {
      throw ApiException.forbidden("The " + CLIENT_HEADER + " header is required.");
    }
  }

  private static ClientInfo clientOf(HttpServletRequest request) {
    return new ClientInfo(request.getHeader(HttpHeaders.USER_AGENT), request.getRemoteAddr());
  }

  private ResponseEntity<TokenResponse> withTokens(
      HttpStatus status, IssuedTokens issued, CurrentUserResponse user) {
    ResponseCookie cookie = cookie(issued.refreshToken(), properties.security().refreshTokenTtl());
    return ResponseEntity.status(status)
        .header(HttpHeaders.SET_COOKIE, cookie.toString())
        .header(HttpHeaders.CACHE_CONTROL, "no-store")
        .body(new TokenResponse(issued.access().value(), issued.access().expiresAt(), user));
  }

  private ResponseEntity<Void> cleared() {
    return ResponseEntity.noContent()
        .header(HttpHeaders.SET_COOKIE, cookie("", Duration.ZERO).toString())
        .build();
  }

  private ResponseCookie cookie(String value, Duration maxAge) {
    return ResponseCookie.from(REFRESH_COOKIE, value)
        .httpOnly(true)
        .secure(properties.security().cookieSecure())
        .sameSite("Strict")
        .path(COOKIE_PATH)
        .maxAge(maxAge)
        .build();
  }
}
