package com.pulsenet.seed;

import com.pulsenet.media.ProcessedImage;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Arc2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Random;
import javax.imageio.ImageIO;

/** Draws geometric avatars and landscapes, so the demo needs no third-party pictures. */
final class SeedArtist {

  private static final Color[][] AVATAR_PALETTES = {
    {rgb(0x1F3A5F), rgb(0xE8B04B), rgb(0xF3EBDD)},
    {rgb(0x2F5D50), rgb(0xF2A48B), rgb(0xF6F1E4)},
    {rgb(0x7A2E3A), rgb(0xF0C6A0), rgb(0xF7EFE6)},
    {rgb(0x3B3F8F), rgb(0x9FC9D9), rgb(0xF4F1EA)},
    {rgb(0xB65C32), rgb(0x24424A), rgb(0xF5E6CF)},
    {rgb(0x4B6B3C), rgb(0xE3D26F), rgb(0xF3F0E0)},
    {rgb(0x20494D), rgb(0xE5735A), rgb(0xEFE7DA)},
    {rgb(0x5A4A78), rgb(0xE9C46A), rgb(0xF1ECF4)},
  };

  /** Sky top, sky bottom, sun, nearest hill. */
  private static final Color[][] SKIES = {
    {rgb(0x274060), rgb(0xF2B28A), rgb(0xFFE3B3), rgb(0x1B2A3A)},
    {rgb(0x7FB2C9), rgb(0xF6E7C8), rgb(0xFFF6DC), rgb(0x2F4F46)},
    {rgb(0x3A2F55), rgb(0xE2796B), rgb(0xFFD08A), rgb(0x1E1A30)},
    {rgb(0xA8C3BC), rgb(0xEEF0E5), rgb(0xFFFFFF), rgb(0x3D5A5B)},
    {rgb(0x1C2C4C), rgb(0x6D7FA8), rgb(0xF4F0DC), rgb(0x0E1726)},
  };

  private final Random random;

  SeedArtist(Random random) {
    this.random = random;
  }

  ProcessedImage avatar() {
    int size = 256;
    Color[] palette = AVATAR_PALETTES[random.nextInt(AVATAR_PALETTES.length)];
    BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_RGB);
    Graphics2D g = graphics(image);
    g.setColor(palette[0]);
    g.fillRect(0, 0, size, size);
    int half = size / 2;
    for (int quadrant = 0; quadrant < 4; quadrant++) {
      int x = (quadrant % 2) * half;
      int y = (quadrant / 2) * half;
      g.setColor(palette[1 + random.nextInt(2)]);
      switch (random.nextInt(5)) {
        case 0 -> g.fill(new Ellipse2D.Double(x + 14, y + 14, half - 28.0, half - 28.0));
        case 1 -> {
          int corner = random.nextInt(4);
          double cx = x + (corner % 2) * half - half;
          double cy = y + (corner / 2) * half - half;
          g.setClip(new Rectangle2D.Double(x, y, half, half));
          g.fill(new Ellipse2D.Double(cx, cy, size, size));
          g.setClip(null);
        }
        case 2 -> g.fill(new Arc2D.Double(x, y, half, half, 90.0 * random.nextInt(4), 180, 0));
        case 3 -> {
          Path2D triangle = new Path2D.Double();
          triangle.moveTo(x, y + half);
          triangle.lineTo(x + half, y + half);
          triangle.lineTo(x + (random.nextBoolean() ? 0 : half), y);
          triangle.closePath();
          g.fill(triangle);
        }
        default -> {
          g.setStroke(new BasicStroke(14));
          for (int ring = 0; ring < 3; ring++) {
            double inset = 14 + ring * 20.0;
            g.draw(new Ellipse2D.Double(x + inset, y + inset, half - 2 * inset, half - 2 * inset));
          }
        }
      }
    }
    g.dispose();
    return encode(image, "png");
  }

  ProcessedImage landscape(int width, int height) {
    Color[] sky = SKIES[random.nextInt(SKIES.length)];
    BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
    Graphics2D g = graphics(image);
    g.setPaint(new GradientPaint(0, 0, sky[0], 0, height * 0.75f, sky[1]));
    g.fillRect(0, 0, width, height);
    double sun = height * (0.10 + random.nextDouble() * 0.10);
    g.setColor(sky[2]);
    g.fill(
        new Ellipse2D.Double(
            width * (0.15 + random.nextDouble() * 0.6),
            height * (0.2 + random.nextDouble() * 0.2),
            sun,
            sun));
    int layers = 4;
    for (int layer = 0; layer < layers; layer++) {
      float depth = (layer + 1f) / layers;
      g.setColor(mix(sky[1], sky[3], depth));
      g.fill(ridge(width, height, height * (0.48 + layer * 0.13), height * 0.09));
    }
    g.dispose();
    return encode(image, "jpeg");
  }

  private Path2D ridge(int width, int height, double base, double amplitude) {
    double phase = random.nextDouble() * Math.PI * 2;
    double frequency = 1.5 + random.nextDouble() * 2;
    Path2D path = new Path2D.Double();
    path.moveTo(0, height);
    for (int x = 0; x <= width; x += 4) {
      double t = (double) x / width * Math.PI * frequency;
      double y =
          base
              + Math.sin(t + phase) * amplitude
              + Math.sin(t * 2.7 + phase * 1.7) * amplitude * 0.4
              + Math.sin(t * 7.3 + phase) * amplitude * 0.08;
      path.lineTo(x, y);
    }
    path.lineTo(width, height);
    path.closePath();
    return path;
  }

  private static Graphics2D graphics(BufferedImage image) {
    Graphics2D g = image.createGraphics();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    return g;
  }

  private static Color mix(Color a, Color b, float share) {
    return new Color(
        Math.round(a.getRed() + (b.getRed() - a.getRed()) * share),
        Math.round(a.getGreen() + (b.getGreen() - a.getGreen()) * share),
        Math.round(a.getBlue() + (b.getBlue() - a.getBlue()) * share));
  }

  private static Color rgb(int value) {
    return new Color(value);
  }

  private static ProcessedImage encode(BufferedImage image, String format) {
    try {
      ByteArrayOutputStream out = new ByteArrayOutputStream();
      ImageIO.write(image, format, out);
      return new ProcessedImage(
          out.toByteArray(), "image/" + format, image.getWidth(), image.getHeight());
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}
