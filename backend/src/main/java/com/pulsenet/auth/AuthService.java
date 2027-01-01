package com.pulsenet.auth;

import com.pulsenet.auth.AuthDtos.CurrentUserResponse;
import com.pulsenet.auth.AuthDtos.LoginRequest;
import com.pulsenet.auth.AuthDtos.RegisterRequest;
import com.pulsenet.auth.SessionService.IssuedTokens;
import com.pulsenet.exception.ApiException;
import com.pulsenet.media.MediaUrls;
import com.pulsenet.profile.Profile;
import com.pulsenet.profile.ProfileRepository;
import com.pulsenet.user.AccountStatusService;
import com.pulsenet.user.Role;
import com.pulsenet.user.RoleRepository;
import com.pulsenet.user.User;
import com.pulsenet.user.UserRepository;
import com.pulsenet.user.UserStatus;
import java.time.Clock;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

  /** Names that would collide with API routes or could be used to impersonate staff. */
  private static final Set<String> RESERVED =
      Set.of("suggestions", "admin", "administrator", "moderator", "pulsenet", "support", "system");

  private final UserRepository users;
  private final RoleRepository roles;
  private final ProfileRepository profiles;
  private final SessionService sessions;
  private final AccountStatusService accountStatus;
  private final AuthenticationManager authenticationManager;
  private final PasswordEncoder passwordEncoder;
  private final Clock clock;

  public AuthService(
      UserRepository users,
      RoleRepository roles,
      ProfileRepository profiles,
      SessionService sessions,
      AccountStatusService accountStatus,
      AuthenticationManager authenticationManager,
      PasswordEncoder passwordEncoder,
      Clock clock) {
    this.users = users;
    this.roles = roles;
    this.profiles = profiles;
    this.sessions = sessions;
    this.accountStatus = accountStatus;
    this.authenticationManager = authenticationManager;
    this.passwordEncoder = passwordEncoder;
    this.clock = clock;
  }

  @Transactional
  public User register(RegisterRequest request, List<String> roleNames) {
    boolean privileged = roleNames.contains(Role.ADMIN);
    if (RESERVED.contains(request.username()) && !privileged
        || users.existsByUsername(request.username())) {
      throw ApiException.conflict("USERNAME_TAKEN", "This username is already taken.");
    }
    if (users.existsByEmail(request.email())) {
      throw ApiException.conflict("EMAIL_TAKEN", "An account with this e-mail already exists.");
    }
    try {
      User user =
          users.saveAndFlush(
              new User(
                  request.username(),
                  request.email(),
                  passwordEncoder.encode(request.password()),
                  roles.findByNameIn(roleNames),
                  clock.instant()));
      profiles.saveAndFlush(new Profile(user.getId(), request.displayName()));
      return user;
    } catch (DataIntegrityViolationException e) {
      // Two simultaneous registrations passed the checks above; the unique constraint decided.
      throw ApiException.conflict("USERNAME_TAKEN", "This username or e-mail was just taken.");
    }
  }

  @Transactional
  public IssuedTokens registerAndOpenSession(RegisterRequest request, ClientInfo client) {
    User user = register(request, List.of(Role.USER));
    return sessions.open(user, client);
  }

  @Transactional
  public IssuedTokens login(LoginRequest request, ClientInfo client) {
    // Constant-time comparison and a dummy hash for unknown users come from Spring Security.
    Authentication authentication =
        authenticationManager.authenticate(
            UsernamePasswordAuthenticationToken.unauthenticated(
                request.login(), request.password()));
    User user = require(Long.parseLong(authentication.getName()));
    if (user.getStatus() == UserStatus.SUSPENDED) {
      throw new ApiException(
          HttpStatus.FORBIDDEN, "ACCOUNT_SUSPENDED", "This account has been suspended.");
    }
    if (user.getStatus() == UserStatus.DEACTIVATED) {
      user.changeStatus(UserStatus.ACTIVE, clock.instant());
      accountStatus.changed(user);
    }
    return sessions.open(user, client);
  }

  @Transactional(readOnly = true)
  public CurrentUserResponse currentUser(long userId) {
    User user = require(userId);
    Profile profile = profiles.findById(userId).orElseThrow(() -> ApiException.notFound("Profile"));
    return new CurrentUserResponse(
        user.getId(),
        user.getUsername(),
        user.getEmail(),
        profile.getDisplayName(),
        MediaUrls.of(profile.getAvatarMediaId()),
        user.roleNames().stream().sorted().toList());
  }

  @Transactional
  public void changePassword(long userId, String current, String replacement, UUID keepSession) {
    User user = requirePassword(userId, current);
    user.changePassword(passwordEncoder.encode(replacement), clock.instant());
    sessions.revokeOthers(userId, keepSession);
  }

  @Transactional
  public void deactivate(long userId, String password) {
    User user = requirePassword(userId, password);
    user.changeStatus(UserStatus.DEACTIVATED, clock.instant());
    accountStatus.changed(user);
    sessions.revokeAll(userId);
  }

  private User requirePassword(long userId, String password) {
    User user = require(userId);
    if (!passwordEncoder.matches(password, user.getPasswordHash())) {
      throw ApiException.badRequest("WRONG_PASSWORD", "The password is incorrect.");
    }
    return user;
  }

  private User require(long userId) {
    return users.findWithRolesById(userId).orElseThrow(() -> ApiException.notFound("User"));
  }
}
