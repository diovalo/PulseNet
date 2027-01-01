package com.pulsenet.seed;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.pulsenet.config.PulseNetProperties;
import com.pulsenet.media.MediaStorage;
import com.pulsenet.support.IntegrationTest;
import java.time.Clock;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.support.TransactionTemplate;

class DemoDataSeederIT extends IntegrationTest {

  private static final Instant ANCHOR = Instant.parse("2026-06-01T12:00:00Z");

  @Autowired TransactionTemplate transaction;
  @Autowired PasswordEncoder passwordEncoder;
  @Autowired MediaStorage storage;

  private DemoDataSeeder seeder(String profile, String password) {
    PulseNetProperties properties = mock(PulseNetProperties.class);
    when(properties.seed()).thenReturn(new PulseNetProperties.Seed(profile, password, 42, ANCHOR));
    return new DemoDataSeeder(
        properties, jdbc, transaction, passwordEncoder, storage, Clock.systemUTC());
  }

  /** Fingerprint of everything that must not depend on ids or the wall clock. */
  private String fingerprint() {
    return jdbc.queryForObject(
        """
        SELECT md5(string_agg(u.username || p.content || p.created_at || p.like_count || p.reply_count, '|' ORDER BY p.id))
        FROM posts p JOIN users u ON u.id = p.author_id WHERE u.origin = 'SEEDED'
        """,
        String.class);
  }

  private void removeSeed() {
    jdbc.execute(
        """
        DELETE FROM posts WHERE root_id IS NOT NULL AND author_id IN (SELECT id FROM users WHERE origin = 'SEEDED')
        """);
    jdbc.execute(
        """
        UPDATE posts SET quote_of_id = NULL WHERE author_id IN (SELECT id FROM users WHERE origin = 'SEEDED')
        """);
    jdbc.execute("DELETE FROM users WHERE origin = 'SEEDED'");
  }

  @Test
  void createsTheAdvertisedAmountsConsistentlyAndReproducibly() {
    try {
      seeder("small", "demo-password-1").run(null);
      assertThat(count("SELECT count(*) FROM users WHERE origin = 'SEEDED'")).isEqualTo(50);
      assertThat(
              count(
                  "SELECT count(*) FROM posts p JOIN users u ON u.id = p.author_id WHERE u.origin = 'SEEDED'"))
          .isEqualTo(500);
      assertThat(
              count(
                  """
                  SELECT (SELECT count(*) FROM likes l JOIN users u ON u.id = l.user_id AND u.origin = 'SEEDED')
                       + (SELECT count(*) FROM bookmarks b JOIN users u ON u.id = b.user_id AND u.origin = 'SEEDED')
                       + (SELECT count(*) FROM reposts r JOIN users u ON u.id = r.user_id AND u.origin = 'SEEDED')
                  """))
          .isEqualTo(2_000);
      assertThat(
              jdbc.queryForList(
                  """
                  SELECT p.id, p.content, p.like_count, p.reply_count, p.deleted_at FROM posts p WHERE like_count <> (SELECT count(*) FROM likes l WHERE l.post_id = p.id)
                     OR reply_count <> (SELECT count(*) FROM posts c WHERE c.parent_id = p.id AND c.deleted_at IS NULL)
                  """))
          .isEmpty();
      String first = fingerprint();

      seeder("small", "demo-password-1").run(null); // second start: nothing to do
      assertThat(fingerprint()).isEqualTo(first);

      removeSeed();
      seeder("small", "demo-password-1").run(null);
      assertThat(fingerprint()).isEqualTo(first);
    } finally {
      removeSeed();
    }
  }

  @Test
  void refusesToRunWithoutAProperPassword() {
    assertThatThrownBy(() -> seeder("small", "").run(null))
        .isInstanceOf(IllegalStateException.class);
  }

  @Test
  void doesNothingByDefault() {
    int before = count("SELECT count(*) FROM users");
    seeder("none", "").run(null);
    seeder(null, null).run(null);
    assertThat(count("SELECT count(*) FROM users")).isEqualTo(before);
  }
}
