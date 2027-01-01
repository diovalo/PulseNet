package com.pulsenet.security;

import com.pulsenet.config.PulseNetProperties;
import java.time.Duration;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

@Configuration
@EnableMethodSecurity
class SecurityConfig {

  private static final String API = "/api/v1";

  /** Read-only content that anonymous visitors may see. */
  private static final String[] PUBLIC_READS = {
    API + "/users/{username}",
    API + "/users/{username}/posts",
    API + "/users/{username}/followers",
    API + "/users/{username}/following",
    API + "/posts/{id:\\d+}",
    API + "/posts/{id:\\d+}/replies",
    API + "/posts/{id:\\d+}/thread",
    API + "/feed/latest",
    API + "/feed/discover",
    API + "/feed/trending",
    API + "/search/users",
    API + "/search/posts",
    API + "/search/hashtags",
    API + "/hashtags/**",
    API + "/media/{id}",
    API + "/docs/**",
    API + "/swagger-ui/**",
    API + "/openapi/**",
  };

  /**
   * CSRF: the API is authenticated by a bearer header that browsers never attach on their own, so
   * the synchroniser-token filter adds nothing. The two endpoints that do rely on a cookie are
   * protected by SameSite=Strict plus a mandatory custom header (see AuthController).
   */
  @Bean
  SecurityFilterChain api(
      HttpSecurity http,
      ActiveAccountJwtConverter jwtConverter,
      ProblemAuthenticationHandlers problems) {
    return http.csrf(csrf -> csrf.disable())
        .cors(cors -> {})
        .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        .formLogin(form -> form.disable())
        .httpBasic(basic -> basic.disable())
        .logout(logout -> logout.disable())
        .authorizeHttpRequests(requests ->
            requests
                // The management port is not published outside the container network.
                .requestMatchers("/actuator/**", "/error")
                .permitAll()
                .requestMatchers(
                    HttpMethod.POST,
                    API + "/auth/register",
                    API + "/auth/login",
                    API + "/auth/refresh",
                    API + "/auth/logout")
                .permitAll()
                // Authenticated by the STOMP CONNECT frame, see StompAuthInterceptor.
                .requestMatchers("/ws")
                .permitAll()
                .requestMatchers(API + "/users/me/**", API + "/users/me")
                .authenticated()
                .requestMatchers(API + "/users/suggestions")
                .authenticated()
                .requestMatchers(HttpMethod.GET, PUBLIC_READS)
                .permitAll()
                .requestMatchers(API + "/admin/**")
                .hasRole("ADMIN")
                .anyRequest()
                .authenticated())
        .oauth2ResourceServer(oauth2 ->
            oauth2
                .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtConverter))
                .authenticationEntryPoint(problems)
                .accessDeniedHandler(problems))
        .exceptionHandling(e -> e.authenticationEntryPoint(problems).accessDeniedHandler(problems))
        .headers(headers ->
            headers.contentSecurityPolicy(csp ->
                csp.policyDirectives(
                    "default-src 'self'; img-src 'self' data:; style-src 'self'"
                        + " 'unsafe-inline'; frame-ancestors 'none'")))
        .build();
  }

  @Bean
  AuthenticationManager authenticationManager(
      UserDetailsService users, PasswordEncoder passwordEncoder) {
    DaoAuthenticationProvider provider = new DaoAuthenticationProvider(users);
    provider.setPasswordEncoder(passwordEncoder);
    return new ProviderManager(provider);
  }

  @Bean
  CorsConfigurationSource corsConfigurationSource(PulseNetProperties properties) {
    CorsConfiguration cors = new CorsConfiguration();
    cors.setAllowedOrigins(properties.security().allowedOrigins());
    cors.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE"));
    cors.setAllowedHeaders(
        List.of("Authorization", "Content-Type", "X-PulseNet-Client", "X-Correlation-ID"));
    cors.setExposedHeaders(List.of("X-Correlation-ID", "Retry-After"));
    cors.setAllowCredentials(true);
    cors.setMaxAge(Duration.ofHours(1));
    UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
    source.registerCorsConfiguration(API + "/**", cors);
    return source;
  }
}
