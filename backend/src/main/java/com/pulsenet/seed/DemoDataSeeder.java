package com.pulsenet.seed;

import com.pulsenet.config.PulseNetProperties;
import com.pulsenet.media.MediaStorage;
import com.pulsenet.media.ProcessedImage;
import com.pulsenet.post.PostText;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Fills an empty database with fictional users and activity.
 *
 * <p>The same seed, profile and anchor time always produce the same data. All accounts are stored
 * with {@code origin = 'SEEDED'}; they are test data and never count as real users. Popularity and
 * activity follow power laws, so the data contains a few hubs and a long quiet tail.
 */
@Component
@Order(10)
public class DemoDataSeeder implements ApplicationRunner {

  private static final Logger log = LoggerFactory.getLogger(DemoDataSeeder.class);
  private static final int BATCH = 1_000;
  private static final Duration HISTORY = Duration.ofDays(30);
  private static final int DEMO = 0;
  private static final int DEMO_ADMIN = 1;

  private final PulseNetProperties.Seed settings;
  private final JdbcTemplate jdbc;
  private final TransactionTemplate transaction;
  private final PasswordEncoder passwordEncoder;
  private final MediaStorage storage;
  private final Clock clock;

  public DemoDataSeeder(
      PulseNetProperties properties,
      JdbcTemplate jdbc,
      TransactionTemplate transaction,
      PasswordEncoder passwordEncoder,
      MediaStorage storage,
      Clock clock) {
    this.settings = properties.seed();
    this.jdbc = jdbc;
    this.transaction = transaction;
    this.passwordEncoder = passwordEncoder;
    this.storage = storage;
    this.clock = clock;
  }

  @Override
  public void run(ApplicationArguments args) {
    String name = settings.profile();
    if (name == null || name.isBlank() || name.equalsIgnoreCase("none")) {
      return;
    }
    SeedProfile profile = SeedProfile.parse(name);
    if (Boolean.TRUE.equals(
        jdbc.queryForObject(
            "SELECT EXISTS (SELECT 1 FROM users WHERE origin = 'SEEDED')", Boolean.class))) {
      log.info("Demo data already present, nothing to do");
      return;
    }
    if (settings.password() == null || settings.password().length() < 10) {
      throw new IllegalStateException("SEED_PASSWORD must have at least 10 characters");
    }
    long started = System.nanoTime();
    transaction.executeWithoutResult(status -> new Run(profile).generate());
    jdbc.execute("ANALYZE");
    log.info(
        "Generated {} demo data in {} ms",
        profile,
        Duration.ofNanos(System.nanoTime() - started).toMillis());
  }

  /** State of one generation run. Users and posts are addressed by index until ids exist. */
  private final class Run {

    private final SeedProfile profile;
    private final Random random = new Random(settings.randomSeed());
    private final SeedText text = new SeedText();
    private final SeedArtist artist = new SeedArtist(new Random(settings.randomSeed() + 1));
    private final Instant anchor = settings.anchor() == null ? clock.instant() : settings.anchor();

    private long[] userIds;
    private String[] usernames;
    private int[] topics;
    private double[] popularity;
    private Post[] posts;
    private final List<Object[]> likes = new ArrayList<>();
    private final List<Object[]> bookmarks = new ArrayList<>();

    private static final class Post {
      int author;
      Instant at;
      int parent = -1;
      int root = -1;
      int quoteOf = -1;
      String text;
      boolean wantsImage;
      long id;
    }

    private record Repost(int user, int post, Instant at) {}

    Run(SeedProfile profile) {
      this.profile = profile;
    }

    void generate() {
      createUsers();
      createFollows();
      planPosts();
      List<Repost> reposts = createInteractions();
      storeTimeline(reposts);
      storeTags();
      storeImages();
      reconcileCounters();
      createNotifications();
      createReports();
    }

    private void createUsers() {
      int count = profile.users;
      userIds = new long[count];
      usernames = new String[count];
      topics = new int[count];
      popularity = new double[count];
      String hash = passwordEncoder.encode(settings.password());
      Set<String> taken =
          new HashSet<>(jdbc.queryForList("SELECT username FROM users", String.class));
      long first = nextIdentity();
      List<Object[]> users = new ArrayList<>(count);
      List<Object[]> profiles = new ArrayList<>(count);
      List<Object[]> roles = new ArrayList<>(count);
      for (int i = 0; i < count; i++) {
        String firstName = text.person("first", random);
        String lastName = text.person("last", random);
        String username = uniqueUsername(firstName, lastName, taken);
        if (i == DEMO) {
          firstName = "Dana";
          lastName = "Falk";
          username = "demo";
        } else if (i == DEMO_ADMIN) {
          firstName = "Robin";
          lastName = "Adler";
          username = "demo_admin";
        }
        userIds[i] = first + i;
        usernames[i] = username;
        topics[i] = random.nextInt(text.topics.size());
        popularity[i] = 1 / Math.pow(i + 4.0, 0.85);
        Instant joined = anchor.minus(HISTORY).minus(Duration.ofHours(random.nextInt(24 * 700)));
        users.add(
            new Object[] {
              userIds[i], username, username + "@demo.pulsenet.local", hash, ts(joined), ts(joined)
            });
        profiles.add(
            new Object[] {
              userIds[i],
              firstName + " " + lastName,
              text.person("bio_start", random) + ". " + text.person("bio_end", random),
              random.nextDouble() < 0.8 ? text.person("city", random) : ""
            });
        roles.add(new Object[] {userIds[i], 1});
      }
      roles.add(new Object[] {userIds[DEMO_ADMIN], 2});
      batch(
          "INSERT INTO users (id, username, email, password_hash, origin, created_at, updated_at)"
              + " VALUES (?, ?, ?, ?, 'SEEDED', ?, ?)",
          users);
      jdbc.queryForObject(
          "SELECT setval(pg_get_serial_sequence('users', 'id'), ?)", Long.class, first + count - 1);
      batch(
          "INSERT INTO profiles (user_id, display_name, bio, location) VALUES (?, ?, ?, ?)",
          profiles);
      batch("INSERT INTO user_roles (user_id, role_id) VALUES (?, ?)", roles);
    }

    private long nextIdentity() {
      return jdbc.queryForObject(
          "SELECT nextval(pg_get_serial_sequence('users', 'id'))", Long.class);
    }

    private String uniqueUsername(String first, String last, Set<String> taken) {
      String base = ascii(first) + "_" + ascii(last);
      String candidate = base;
      for (int suffix = 2; !taken.add(candidate); suffix++) {
        candidate = base + suffix;
      }
      return candidate;
    }

    private static String ascii(String name) {
      return name.toLowerCase(Locale.ROOT).replaceAll("[^a-z]", "");
    }

    /** Preferential attachment with a bias towards accounts that share the same topic. */
    private void createFollows() {
      Weighted byPopularity = new Weighted(profile.users, i -> popularity[i]);
      List<Object[]> rows = new ArrayList<>();
      for (int follower = 0; follower < profile.users; follower++) {
        int wanted =
            Math.min(
                profile.users / 2,
                (int) Math.max(2, profile.averageFollows * -Math.log(1 - random.nextDouble())));
        if (follower == DEMO) {
          wanted = Math.min(profile.users / 2, profile.averageFollows * 2);
        }
        Set<Integer> chosen = new HashSet<>();
        for (int attempt = 0; attempt < wanted * 6 && chosen.size() < wanted; attempt++) {
          int followee = byPopularity.draw(random);
          boolean related = topics[followee] == topics[follower] || random.nextDouble() < 0.6;
          if (followee != follower && related && chosen.add(followee)) {
            Instant at =
                anchor.minus(Duration.ofMinutes(random.nextInt((int) HISTORY.toMinutes())));
            rows.add(new Object[] {userIds[follower], userIds[followee], ts(at)});
          }
        }
      }
      rows.sort(Comparator.comparing(row -> (Timestamp) row[2]));
      batch("INSERT INTO follows (follower_id, followee_id, created_at) VALUES (?, ?, ?)", rows);
    }

    private void planPosts() {
      Weighted authors = new Weighted(profile.users, i -> Math.pow(popularity[i], 0.7));
      Instant[] times = new Instant[profile.posts];
      for (int i = 0; i < times.length; i++) {
        // Squaring the uniform value makes recent days busier than old ones.
        double age = Math.pow(random.nextDouble(), 1.6);
        times[i] = anchor.minusSeconds(60 + (long) (age * HISTORY.toSeconds()));
      }
      Arrays.sort(times);
      posts = new Post[profile.posts];
      int[] turns = new int[text.topics.size()];
      Arrays.setAll(turns, i -> random.nextInt(8));
      for (int i = 0; i < posts.length; i++) {
        Post post = new Post();
        post.author = authors.draw(random);
        post.at = times[i];
        double kind = random.nextDouble();
        if (i > 10 && kind < 0.28) {
          reply(post, i);
        } else if (i > 10 && kind < 0.32) {
          post.quoteOf = topLevelBefore(i);
          post.text = text.quote(random);
        } else {
          int topic =
              random.nextDouble() < 0.7 ? topics[post.author] : random.nextInt(turns.length);
          SeedText.Draft draft = text.post(topic, turns[topic]++, random);
          post.text = draft.text();
          post.wantsImage = draft.wantsImage();
        }
        posts[i] = post;
      }
    }

    private void reply(Post post, int index) {
      int parent = recentBefore(index);
      post.parent = parent;
      post.root = posts[parent].root < 0 ? parent : posts[parent].root;
      post.text = text.reply(random);
      if (post.author == posts[parent].author) {
        post.author = (post.author + 1 + random.nextInt(profile.users - 1)) % profile.users;
      }
      if (random.nextDouble() < 0.12) {
        post.text = "@" + usernames[posts[parent].author] + " " + post.text;
      }
    }

    /** Conversations happen around recent posts: the distance is exponentially distributed. */
    private int recentBefore(int index) {
      int distance = 1 + (int) (-Math.log(1 - random.nextDouble()) * 40);
      return Math.max(0, index - distance);
    }

    private int topLevelBefore(int index) {
      int candidate = recentBefore(index);
      while (posts[candidate].parent >= 0) {
        candidate = posts[candidate].parent;
      }
      return candidate;
    }

    private List<Repost> createInteractions() {
      Weighted targets =
          new Weighted(
              posts.length,
              i ->
                  (posts[i].parent < 0 ? 1.0 : 0.15)
                      * Math.pow(popularity[posts[i].author], 0.6)
                      * Math.pow(random.nextDouble(), 3));
      Weighted actors = new Weighted(profile.users, i -> Math.pow(popularity[i], 0.5));
      Set<Long> seen = new HashSet<>();
      List<Repost> reposts = new ArrayList<>();
      long guard = profile.interactions * 40L;
      int created = 0;
      while (created < profile.interactions && guard-- > 0) {
        int user = actors.draw(random);
        int target = targets.draw(random);
        double dice = random.nextDouble();
        int kind = dice < 0.76 ? 0 : dice < 0.88 ? 1 : 2;
        if (kind == 2 && posts[target].parent >= 0
            || !seen.add(((long) user * posts.length + target) * 3 + kind)) {
          continue;
        }
        Instant at = after(posts[target].at);
        switch (kind) {
          case 0 -> likes.add(new Object[] {user, target, ts(at)});
          case 1 -> bookmarks.add(new Object[] {user, target, ts(at)});
          default -> reposts.add(new Repost(user, target, at));
        }
        created++;
      }
      return reposts;
    }

    private Instant after(Instant start) {
      long delay = (long) (-Math.log(1 - random.nextDouble()) * Duration.ofHours(5).toSeconds());
      Instant at = start.plusSeconds(delay + 5);
      return at.isBefore(anchor) ? at : anchor.minusSeconds(random.nextInt(50));
    }

    /** Merges posts and reposts by time, so that ids from the shared sequence are chronological. */
    private void storeTimeline(List<Repost> reposts) {
      reposts.sort(Comparator.comparing(Repost::at));
      long id = jdbc.queryForObject("SELECT nextval('timeline_id_seq')", Long.class);
      List<Object[]> postRows = new ArrayList<>(posts.length);
      List<Object[]> repostRows = new ArrayList<>(reposts.size());
      int next = 0;
      for (Post post : posts) {
        while (next < reposts.size() && reposts.get(next).at().isBefore(post.at)) {
          repostRows.add(repostRow(id++, reposts.get(next++)));
        }
        post.id = id++;
        postRows.add(
            new Object[] {
              post.id,
              userIds[post.author],
              post.text,
              idOf(post.parent),
              idOf(post.root),
              idOf(post.quoteOf),
              ts(post.at)
            });
      }
      while (next < reposts.size()) {
        repostRows.add(repostRow(id++, reposts.get(next++)));
      }
      batch(
          "INSERT INTO posts (id, author_id, content, parent_id, root_id, quote_of_id, created_at)"
              + " VALUES (?, ?, ?, ?, ?, ?, ?)",
          postRows);
      batch(
          "INSERT INTO reposts (id, user_id, post_id, created_at) VALUES (?, ?, ?, ?)", repostRows);
      jdbc.queryForObject("SELECT setval('timeline_id_seq', ?)", Long.class, id);
      batch("INSERT INTO likes (user_id, post_id, created_at) VALUES (?, ?, ?)", resolve(likes));
      batch(
          "INSERT INTO bookmarks (user_id, post_id, created_at) VALUES (?, ?, ?)",
          resolve(bookmarks));
    }

    private Object[] repostRow(long id, Repost repost) {
      return new Object[] {id, userIds[repost.user()], posts[repost.post()].id, ts(repost.at())};
    }

    private List<Object[]> resolve(List<Object[]> rows) {
      rows.sort(Comparator.comparing(row -> (Timestamp) row[2]));
      return rows.stream()
          .map(row -> new Object[] {userIds[(int) row[0]], posts[(int) row[1]].id, row[2]})
          .toList();
    }

    private Long idOf(int index) {
      return index < 0 ? null : posts[index].id;
    }

    private void storeTags() {
      Map<String, Integer> hashtags = new HashMap<>();
      List<Object[]> postTags = new ArrayList<>();
      List<Object[]> mentions = new ArrayList<>();
      for (Post post : posts) {
        for (String tag : PostText.hashtags(post.text)) {
          hashtags.merge(tag, 1, Integer::sum);
          postTags.add(new Object[] {post.id, tag});
        }
        for (String name : PostText.mentions(post.text)) {
          mentions.add(new Object[] {post.id, name});
        }
      }
      batch(
          "INSERT INTO hashtags (tag) VALUES (?) ON CONFLICT DO NOTHING",
          hashtags.keySet().stream().sorted().map(tag -> new Object[] {tag}).toList());
      batch(
          "INSERT INTO post_hashtags (post_id, hashtag_id) SELECT ?, id FROM hashtags WHERE tag = ?",
          postTags);
      batch(
          "INSERT INTO mentions (post_id, user_id) SELECT ?, id FROM users WHERE username = ?",
          mentions);
    }

    private void storeImages() {
      int withImages = Math.min(profile.usersWithImages, profile.users);
      for (int i = 0; i < withImages; i++) {
        // A few accounts stay without a picture, to show the fallback avatar.
        if (i > 1 && i % 9 == 0) {
          continue;
        }
        UUID avatar = store("avatar-" + i, userIds[i], artist.avatar());
        jdbc.update(
            "UPDATE profiles SET avatar_media_id = ? WHERE user_id = ?", avatar, userIds[i]);
        if (i < 60) {
          UUID cover = store("cover-" + i, userIds[i], artist.landscape(1200, 400));
          jdbc.update(
              "UPDATE profiles SET cover_media_id = ? WHERE user_id = ?", cover, userIds[i]);
        }
      }
      if (withImages == 0) {
        return;
      }
      int stored = 0;
      for (int i = posts.length - 1; i >= 0 && stored < 120; i--) {
        Post post = posts[i];
        if (post.wantsImage) {
          UUID picture = store("post-" + i, userIds[post.author], artist.landscape(1200, 800));
          jdbc.update(
              "INSERT INTO post_media (post_id, media_id, position, alt_text) VALUES (?, ?, 0, ?)",
              post.id,
              picture,
              "Illustration of layered hills under a wide sky with a low sun");
          stored++;
        }
      }
    }

    private UUID store(String key, long ownerId, ProcessedImage image) {
      UUID id =
          UUID.nameUUIDFromBytes(
              (settings.randomSeed() + key + ownerId).getBytes(StandardCharsets.UTF_8));
      String extension = image.contentType().equals("image/png") ? "png" : "jpg";
      String storageKey = id.toString().substring(0, 2) + "/" + id + "." + extension;
      storage.write(storageKey, image.bytes());
      jdbc.update(
          "INSERT INTO media (id, owner_id, storage_key, content_type, size_bytes, width, height)"
              + " VALUES (?, ?, ?, ?, ?, ?, ?)",
          id,
          ownerId,
          storageKey,
          image.contentType(),
          image.bytes().length,
          image.width(),
          image.height());
      return id;
    }

    private void reconcileCounters() {
      jdbc.update(
          """
          UPDATE posts p SET
            like_count   = (SELECT count(*) FROM likes l WHERE l.post_id = p.id),
            repost_count = (SELECT count(*) FROM reposts r WHERE r.post_id = p.id),
            reply_count  = (SELECT count(*) FROM posts c WHERE c.parent_id = p.id),
            quote_count  = (SELECT count(*) FROM posts q WHERE q.quote_of_id = p.id)
          WHERE p.author_id IN (SELECT id FROM users WHERE origin = 'SEEDED')
          """);
      jdbc.update(
          """
          UPDATE profiles pr SET
            follower_count  = (SELECT count(*) FROM follows f WHERE f.followee_id = pr.user_id),
            following_count = (SELECT count(*) FROM follows f WHERE f.follower_id = pr.user_id),
            post_count      = (SELECT count(*) FROM posts p
                               WHERE p.author_id = pr.user_id AND p.parent_id IS NULL)
          WHERE pr.user_id IN (SELECT id FROM users WHERE origin = 'SEEDED')
          """);
    }

    /** Recent activity becomes notifications; everything older than six hours counts as read. */
    private void createNotifications() {
      jdbc.update(
          """
          INSERT INTO notifications (recipient_id, actor_id, type, post_id, created_at, read_at)
          SELECT recipient, actor, type, post, at,
                 CASE WHEN at < ?::timestamptz - interval '6 hours' THEN at + interval '1 hour' END
          FROM (
            SELECT p.author_id AS recipient, l.user_id AS actor, 'LIKE' AS type, p.id AS post, l.created_at AS at
              FROM likes l JOIN posts p ON p.id = l.post_id
            UNION ALL
            SELECT p.author_id, r.user_id, 'REPOST', p.id, r.created_at
              FROM reposts r JOIN posts p ON p.id = r.post_id
            UNION ALL
            SELECT parent.author_id, c.author_id, 'REPLY', c.id, c.created_at
              FROM posts c JOIN posts parent ON parent.id = c.parent_id
            UNION ALL
            SELECT q.author_id, c.author_id, 'QUOTE', c.id, c.created_at
              FROM posts c JOIN posts q ON q.id = c.quote_of_id
            UNION ALL
            SELECT followee_id, follower_id, 'FOLLOW', NULL, created_at FROM follows
          ) e
          WHERE recipient <> actor AND at > ?::timestamptz - interval '7 days'
            AND recipient IN (SELECT id FROM users WHERE origin = 'SEEDED')
          ORDER BY at
          """,
          ts(anchor),
          ts(anchor));
    }

    private void createReports() {
      String[] reasons = {"SPAM", "HARASSMENT", "MISINFORMATION", "OTHER"};
      String[] details = {
        "Posts the same text again and again.",
        "The tone in this thread is getting personal.",
        "I think the numbers in this post are wrong.",
        "Not sure whether this belongs here."
      };
      int created = 0;
      for (int i = posts.length - 5; i >= 0 && created < reasons.length; i -= 7) {
        int reporter = 5 + created;
        int author = posts[i].author;
        if (author == reporter || author <= DEMO_ADMIN) {
          continue;
        }
        jdbc.update(
            "INSERT INTO reports (reporter_id, post_id, reported_user_id, reason, details, created_at)"
                + " VALUES (?, ?, ?, ?, ?, ?)",
            userIds[reporter],
            posts[i].id,
            userIds[author],
            reasons[created],
            details[created],
            ts(anchor.minus(Duration.ofMinutes(35L * (created + 1)))));
        created++;
      }
    }

    private void batch(String sql, List<Object[]> rows) {
      for (int from = 0; from < rows.size(); from += BATCH) {
        jdbc.batchUpdate(sql, rows.subList(from, Math.min(from + BATCH, rows.size())));
      }
    }

    private static Timestamp ts(Instant instant) {
      return Timestamp.from(instant);
    }
  }
}
