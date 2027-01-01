package com.pulsenet.security;

import com.pulsenet.user.AccountStatusService;
import com.pulsenet.user.UserStatus;
import java.util.List;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

/**
 * Maps the token to authorities and rejects tokens of suspended or deactivated accounts, so that a
 * suspension takes effect immediately and not only when the access token expires.
 */
@Component
public class ActiveAccountJwtConverter implements Converter<Jwt, AbstractAuthenticationToken> {

  private final AccountStatusService accounts;

  public ActiveAccountJwtConverter(AccountStatusService accounts) {
    this.accounts = accounts;
  }

  @Override
  public AbstractAuthenticationToken convert(Jwt jwt) {
    long userId = Long.parseLong(jwt.getSubject());
    if (accounts.statusOf(userId).status() != UserStatus.ACTIVE) {
      throw new InvalidBearerTokenException("Account is not active");
    }
    List<String> roles = jwt.getClaimAsStringList(TokenService.CLAIM_ROLES);
    List<SimpleGrantedAuthority> authorities =
        (roles == null ? List.<String>of() : roles)
            .stream().map(role -> new SimpleGrantedAuthority("ROLE_" + role)).toList();
    return new JwtAuthenticationToken(jwt, authorities, jwt.getSubject());
  }
}
