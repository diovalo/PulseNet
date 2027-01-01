package com.pulsenet.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.pulsenet.config.PulseNetProperties;
import com.pulsenet.support.IntegrationTest;
import com.pulsenet.user.UserRepository;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class AdminBootstrapIT extends IntegrationTest {

  @Autowired AuthService auth;
  @Autowired UserRepository users;
  @Autowired Validator validator;

  private void start(String username, String email, String password) {
    PulseNetProperties properties = mock(PulseNetProperties.class);
    when(properties.bootstrapAdmin())
        .thenReturn(new PulseNetProperties.BootstrapAdmin(username, email, password));
    new AdminBootstrap(properties, auth, users, validator).run(null);
  }

  @Test
  void createsTheAdministratorOnce() {
    String name = uniqueName("boss");
    start(name, name + "@test.local", "first-password");
    start(name, name + "@test.local", "ignored-password");
    assertThat(users.findByUsername(name).orElseThrow().isAdmin()).isTrue();
  }

  @Test
  void weakSettingsStopTheApplicationInsteadOfCreatingAWeakAccount() {
    String name = uniqueName("boss");
    assertThatThrownBy(() -> start(name, "not-a-mail", "short"))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("password")
        .hasMessageNotContaining("short\"");
    assertThat(users.existsByUsername(name)).isFalse();
  }

  @Test
  void doesNothingWithoutSettings() {
    int before = count("SELECT count(*) FROM users");
    start("", "", "");
    assertThat(count("SELECT count(*) FROM users")).isEqualTo(before);
  }
}
