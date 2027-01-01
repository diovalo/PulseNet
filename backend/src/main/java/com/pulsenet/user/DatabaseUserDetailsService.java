package com.pulsenet.user;

import java.util.Optional;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Loads a login identity by username or e-mail address. */
@Service
class DatabaseUserDetailsService implements UserDetailsService {

  private final UserRepository users;

  DatabaseUserDetailsService(UserRepository users) {
    this.users = users;
  }

  @Override
  @Transactional(readOnly = true)
  public UserDetails loadUserByUsername(String login) {
    Optional<User> found =
        login.contains("@") ? users.findByEmail(login) : users.findByUsername(login);
    User user = found.orElseThrow(() -> new UsernameNotFoundException("unknown login"));
    // The account status is checked by AuthService after the password matched, so that a wrong
    // password never reveals whether an account is suspended.
    return org.springframework.security.core.userdetails.User.withUsername(user.getId().toString())
        .password(user.getPasswordHash())
        .roles(user.roleNames().toArray(String[]::new))
        .build();
  }
}
