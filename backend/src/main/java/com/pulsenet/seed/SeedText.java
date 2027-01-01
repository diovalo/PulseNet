package com.pulsenet.seed;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.core.io.ClassPathResource;

/** Loads the original demo texts from {@code resources/seed} and fills their placeholders. */
final class SeedText {

  private static final Pattern SLOT = Pattern.compile("\\{(\\w+)}");
  private static final String IMAGE_MARKER = "[image] ";

  final List<Topic> topics = new ArrayList<>();
  private final Map<String, List<String>> slots;
  private final Map<String, List<String>> people;
  private final List<String> replies;
  private final List<String> quotes;

  record Topic(String name, List<String> tags, List<String> templates) {}

  record Draft(String text, boolean wantsImage) {}

  SeedText() {
    this.slots = keyed("slots.txt");
    this.people = keyed("people.txt");
    this.replies = lines("replies.txt");
    this.quotes = lines("quotes.txt");
    for (String line : lines("posts.txt")) {
      if (line.startsWith("@topic ")) {
        String[] parts = line.substring(7).split("\\|");
        topics.add(new Topic(parts[0].strip(), values(parts[1], ","), new ArrayList<>()));
      } else {
        topics.getLast().templates().add(line);
      }
    }
  }

  /** {@code turn} walks through the templates, so that repeats are as far apart as possible. */
  Draft post(int topicIndex, int turn, Random random) {
    Topic topic = topics.get(topicIndex);
    String template = topic.templates().get(turn % topic.templates().size());
    boolean image = template.startsWith(IMAGE_MARKER);
    String text = image ? template.substring(IMAGE_MARKER.length()) : template;
    Matcher matcher = SLOT.matcher(text);
    String filled =
        matcher.replaceAll(match ->
            match.group(1).equals("tag")
                ? tags(topic, random)
                : pick(slots.get(match.group(1)), random));
    return new Draft(filled.strip(), image);
  }

  private static String tags(Topic topic, Random random) {
    double dice = random.nextDouble();
    if (dice < 0.35) {
      return "";
    }
    // The first tag of a topic dominates, which creates natural trends.
    String first = random.nextDouble() < 0.6 ? topic.tags().getFirst() : pick(topic.tags(), random);
    String second = pick(topic.tags(), random);
    return dice < 0.8 || first.equals(second) ? "#" + first : "#" + first + " #" + second;
  }

  String reply(Random random) {
    return pick(replies, random);
  }

  String quote(Random random) {
    return pick(quotes, random);
  }

  String person(String part, Random random) {
    return pick(people.get(part), random);
  }

  List<String> people(String part) {
    return people.get(part);
  }

  private static String pick(List<String> values, Random random) {
    return values.get(random.nextInt(values.size()));
  }

  private static Map<String, List<String>> keyed(String file) {
    Map<String, List<String>> result = new HashMap<>();
    for (String line : lines(file)) {
      String[] parts = line.split(" = ", 2);
      result.put(parts[0], values(parts[1], "\\|"));
    }
    return result;
  }

  private static List<String> values(String joined, String separator) {
    return List.of(joined.strip().split("\\s*" + separator + "\\s*"));
  }

  private static List<String> lines(String file) {
    try (var in = new ClassPathResource("seed/" + file).getInputStream()) {
      return new String(in.readAllBytes(), StandardCharsets.UTF_8)
          .lines()
          .filter(line -> !line.isBlank())
          .toList();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}
