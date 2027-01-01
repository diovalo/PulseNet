package com.pulsenet.media;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.pulsenet.config.PulseNetProperties;
import com.pulsenet.exception.ApiException;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Arrays;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class ImageProcessorTest {

  private final ImageProcessor processor = processor(1_000_000);

  private static ImageProcessor processor(long maxPixels) {
    PulseNetProperties properties = mock(PulseNetProperties.class);
    when(properties.media())
        .thenReturn(new PulseNetProperties.Media(Path.of("unused"), maxPixels, 400));
    return new ImageProcessor(properties);
  }

  /** Left half red, right half blue. */
  static byte[] picture(int width, int height, String format) throws IOException {
    BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
    Graphics2D g = image.createGraphics();
    g.setColor(Color.RED);
    g.fillRect(0, 0, width / 2, height);
    g.setColor(Color.BLUE);
    g.fillRect(width / 2, 0, width / 2, height);
    g.dispose();
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    ImageIO.write(image, format, out);
    return out.toByteArray();
  }

  private static byte[] withOrientation(byte[] jpeg, int orientation) {
    ByteBuffer exif = ByteBuffer.allocate(2 + 2 + 6 + 8 + 2 + 12 + 4);
    exif.putShort((short) 0xFFE1).putShort((short) (exif.capacity() - 2));
    exif.put("Exif\0\0".getBytes(StandardCharsets.US_ASCII));
    exif.putShort((short) 0x4D4D).putShort((short) 42).putInt(8);
    exif.putShort((short) 1);
    exif.putShort((short) 0x0112).putShort((short) 3).putInt(1).putShort((short) orientation);
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    out.write(jpeg, 0, 2);
    out.writeBytes(exif.array());
    out.write(jpeg, 2, jpeg.length - 2);
    return out.toByteArray();
  }

  private static boolean isRed(BufferedImage image, double x, double y) {
    Color color =
        new Color(image.getRGB((int) (image.getWidth() * x), (int) (image.getHeight() * y)));
    return color.getRed() > 200 && color.getBlue() < 80;
  }

  @ParameterizedTest
  @CsvSource({"jpeg, image/jpeg", "png, image/png"})
  void acceptsJpegAndPng(String format, String contentType) throws IOException {
    ProcessedImage result = processor.process(picture(100, 60, format));
    assertThat(result.contentType()).isEqualTo(contentType);
    assertThat(result.width()).isEqualTo(100);
    assertThat(result.height()).isEqualTo(60);
  }

  @Test
  void largeImagesAreScaledDownKeepingTheirProportions() throws IOException {
    ProcessedImage result = processor.process(picture(1000, 500, "jpeg"));
    assertThat(result.width()).isEqualTo(400);
    assertThat(result.height()).isEqualTo(200);
  }

  @ParameterizedTest
  @ValueSource(strings = {"<svg onload=alert(1)>", "GIF89a", "", "%PDF-1.7", "\u0089PNG broken"})
  void rejectsEverythingElse(String content) {
    assertThatThrownBy(() -> processor.process(content.getBytes(StandardCharsets.ISO_8859_1)))
        .isInstanceOfSatisfying(
            ApiException.class, e -> assertThat(e.code()).isEqualTo("UNSUPPORTED_IMAGE"));
  }

  @Test
  void rejectsGifAlthoughJavaCouldDecodeIt() throws IOException {
    byte[] gif = picture(10, 10, "gif");
    assertThatThrownBy(() -> processor.process(gif)).isInstanceOf(ApiException.class);
  }

  @Test
  void rejectsDecompressionBombsByTheirHeader() throws IOException {
    byte[] png = picture(200, 200, "png");
    assertThatThrownBy(() -> processor(10_000).process(png))
        .isInstanceOfSatisfying(
            ApiException.class, e -> assertThat(e.code()).isEqualTo("IMAGE_TOO_LARGE"));
  }

  @Test
  void payloadBehindTheImageIsRemoved() throws IOException {
    byte[] png = picture(20, 20, "png");
    byte[] payload = "<?php evil ?>".getBytes(StandardCharsets.US_ASCII);
    byte[] combined = Arrays.copyOf(png, png.length + payload.length);
    System.arraycopy(payload, 0, combined, png.length, payload.length);
    String stored = new String(processor.process(combined).bytes(), StandardCharsets.ISO_8859_1);
    assertThat(stored).doesNotContain("evil");
  }

  @Test
  void appliesExifRotationAndDropsTheMetadata() throws IOException {
    byte[] rotated = withOrientation(picture(100, 60, "jpeg"), 6);
    ProcessedImage result = processor.process(rotated);
    assertThat(result.width()).isEqualTo(60);
    assertThat(result.height()).isEqualTo(100);
    BufferedImage image = ImageIO.read(new ByteArrayInputStream(result.bytes()));
    assertThat(isRed(image, 0.5, 0.1)).isTrue(); // left becomes top after 90 degrees clockwise
    assertThat(isRed(image, 0.5, 0.9)).isFalse();
    assertThat(new String(result.bytes(), StandardCharsets.ISO_8859_1)).doesNotContain("Exif");
  }

  @ParameterizedTest
  @CsvSource({"1, true", "2, false", "3, false", "4, true"})
  void mirroredAndUpsideDownOrientations(int orientation, boolean redOnTheLeft) throws IOException {
    ProcessedImage result =
        processor.process(withOrientation(picture(100, 60, "jpeg"), orientation));
    BufferedImage image = ImageIO.read(new ByteArrayInputStream(result.bytes()));
    assertThat(isRed(image, 0.1, 0.5)).isEqualTo(redOnTheLeft);
  }

  @ParameterizedTest
  @CsvSource({"5, true", "6, true", "7, false", "8, false"})
  void sidewaysOrientations(int orientation, boolean redOnTop) throws IOException {
    ProcessedImage result =
        processor.process(withOrientation(picture(100, 60, "jpeg"), orientation));
    BufferedImage image = ImageIO.read(new ByteArrayInputStream(result.bytes()));
    assertThat(isRed(image, 0.5, 0.1)).isEqualTo(redOnTop);
  }

  @Test
  void brokenExifCountsAsNormalOrientation() throws IOException {
    byte[] jpeg = withOrientation(picture(100, 60, "jpeg"), 99);
    assertThat(ExifOrientation.read(jpeg)).isEqualTo(ExifOrientation.NORMAL);
    assertThat(ExifOrientation.read(new byte[] {1, 2})).isEqualTo(ExifOrientation.NORMAL);
  }
}
