package com.pulsenet.security;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import com.pulsenet.config.PulseNetProperties;
import java.security.SecureRandom;
import java.time.Clock;
import java.util.Base64;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

@Configuration
class JwtConfig {

  private static final Logger log = LoggerFactory.getLogger(JwtConfig.class);
  private static final int MIN_KEY_BYTES = 32;

  @Bean
  Clock clock() {
    return Clock.systemUTC();
  }

  @Bean
  PasswordEncoder passwordEncoder() {
    return PasswordEncoderFactories.createDelegatingPasswordEncoder(); // {bcrypt}, upgradeable
  }

  @Bean
  SecretKey jwtKey(PulseNetProperties properties) {
    String configured = properties.security().jwtSecret();
    byte[] key;
    if (configured == null || configured.isBlank()) {
      log.warn("JWT_SECRET is not set: using a random key. Access tokens end with this process.");
      key = new byte[MIN_KEY_BYTES];
      new SecureRandom().nextBytes(key);
    } else {
      key = Base64.getDecoder().decode(configured.strip());
      if (key.length < MIN_KEY_BYTES) {
        throw new IllegalStateException("JWT_SECRET must decode to at least 32 bytes");
      }
    }
    return new SecretKeySpec(key, "HmacSHA256");
  }

  @Bean
  JwtEncoder jwtEncoder(SecretKey jwtKey) {
    return new NimbusJwtEncoder(new ImmutableSecret<>(jwtKey));
  }

  @Bean
  JwtDecoder jwtDecoder(SecretKey jwtKey, PulseNetProperties properties) {
    NimbusJwtDecoder decoder =
        NimbusJwtDecoder.withSecretKey(jwtKey).macAlgorithm(MacAlgorithm.HS256).build();
    decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(properties.security().issuer()));
    return decoder;
  }
}
