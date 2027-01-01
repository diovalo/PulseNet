package com.pulsenet.security;

import com.pulsenet.config.PulseNetProperties;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.Collection;
import java.util.HexFormat;
import java.util.UUID;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

/** Issues JWT access tokens and opaque refresh tokens. Cryptography is Spring Security / JDK. */
@Service
public class TokenService {

  public static final String CLAIM_ROLES = "roles";
  public static final String CLAIM_SESSION = "sid";
  private static final int REFRESH_TOKEN_BYTES = 32;

  private final JwtEncoder encoder;
  private final PulseNetProperties.Security settings;
  private final Clock clock;
  private final SecureRandom random = new SecureRandom();

  public TokenService(JwtEncoder encoder, PulseNetProperties properties, Clock clock) {
    this.encoder = encoder;
    this.settings = properties.security();
    this.clock = clock;
  }

  public AccessToken issueAccessToken(long userId, Collection<String> roles, UUID sessionFamily) {
    Instant now = clock.instant();
    Instant expiresAt = now.plus(settings.accessTokenTtl());
    JwtClaimsSet claims =
        JwtClaimsSet.builder()
            .issuer(settings.issuer())
            .subject(Long.toString(userId))
            .issuedAt(now)
            .expiresAt(expiresAt)
            .id(UUID.randomUUID().toString())
            .claim(CLAIM_ROLES, roles.stream().sorted().toList())
            .claim(CLAIM_SESSION, sessionFamily.toString())
            .build();
    JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
    String value = encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    return new AccessToken(value, expiresAt);
  }

  /** 256 bits of randomness; only its hash is persisted. */
  public String newRefreshToken() {
    byte[] bytes = new byte[REFRESH_TOKEN_BYTES];
    random.nextBytes(bytes);
    return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
  }

  /**
   * A fast hash is sufficient here: unlike a password, the input already has full entropy and
   * cannot be guessed.
   */
  public static String hash(String refreshToken) {
    try {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      return HexFormat.of()
          .formatHex(digest.digest(refreshToken.getBytes(StandardCharsets.US_ASCII)));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }

  public record AccessToken(String value, Instant expiresAt) {}
}
