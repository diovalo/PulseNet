package com.pulsenet.security;

import com.pulsenet.exception.ApiException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

/** Reads the caller's id from the verified access token. */
@Component
public class CurrentUser {

  /** The caller's id, or {@code null} for an anonymous request. */
  public Long idOrNull() {
    Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
    if (authentication instanceof JwtAuthenticationToken token) {
      return Long.valueOf(token.getToken().getSubject());
    }
    return null;
  }

  public long id() {
    Long id = idOrNull();
    if (id == null) {
      throw ApiException.unauthorized("UNAUTHENTICATED", "Sign in to continue.");
    }
    return id;
  }

  /** The refresh-token family of the current session. */
  public String sessionFamily() {
    Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
    return authentication instanceof JwtAuthenticationToken token
        ? token.getToken().getClaimAsString(TokenService.CLAIM_SESSION)
        : null;
  }
}
