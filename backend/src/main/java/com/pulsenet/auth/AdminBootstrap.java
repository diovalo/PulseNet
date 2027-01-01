package com.pulsenet.auth;

import com.pulsenet.auth.AuthDtos.RegisterRequest;
import com.pulsenet.config.PulseNetProperties;
import com.pulsenet.user.Role;
import com.pulsenet.user.UserRepository;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import java.util.List;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/** Creates the first administrator from environment variables, once. */
@Component
class AdminBootstrap implements ApplicationRunner {

  private static final Logger log = LoggerFactory.getLogger(AdminBootstrap.class);

  private final PulseNetProperties.BootstrapAdmin settings;
  private final AuthService auth;
  private final UserRepository users;
  private final Validator validator;

  AdminBootstrap(
      PulseNetProperties properties, AuthService auth, UserRepository users, Validator validator) {
    this.settings = properties.bootstrapAdmin();
    this.auth = auth;
    this.users = users;
    this.validator = validator;
  }

  @Override
  public void run(ApplicationArguments args) {
    if (settings.username() == null || settings.username().isBlank()) {
      return;
    }
    RegisterRequest request =
        new RegisterRequest(
            settings.username(), settings.email(), settings.username(), settings.password());
    if (users.existsByUsername(request.username())) {
      return;
    }
    Set<ConstraintViolation<RegisterRequest>> violations = validator.validate(request);
    if (!violations.isEmpty()) {
      throw new IllegalStateException(
          "Invalid ADMIN_* settings: "
              + violations.stream()
                  .map(v -> v.getPropertyPath() + " " + v.getMessage())
                  .sorted()
                  .toList());
    }
    auth.register(request, List.of(Role.USER, Role.ADMIN));
    log.info("Created administrator '{}'", request.username());
  }
}
