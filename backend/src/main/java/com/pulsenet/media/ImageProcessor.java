package com.pulsenet.media;

import com.pulsenet.config.PulseNetProperties;
import com.pulsenet.exception.ApiException;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Iterator;
import java.util.Locale;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * Validates an upload by decoding it and stores only a freshly encoded copy.
 *
 * <p>The client's file name and Content-Type are never trusted. Re-encoding removes metadata and
 * any payload hidden behind the image data.
 */
@Component
public class ImageProcessor {

  private final PulseNetProperties.Media settings;

  public ImageProcessor(PulseNetProperties properties) {
    this.settings = properties.media();
  }

  public ProcessedImage process(byte[] upload) {
    try (ImageInputStream input =
        ImageIO.createImageInputStream(new ByteArrayInputStream(upload))) {
      Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
      if (!readers.hasNext()) {
        throw unsupported();
      }
      ImageReader reader = readers.next();
      try {
        reader.setInput(input, true, true);
        String format = reader.getFormatName().toLowerCase(Locale.ROOT);
        boolean png = format.equals("png");
        if (!png && !format.equals("jpeg")) {
          throw unsupported();
        }
        // Read the header first: a small file can declare enormous dimensions.
        long pixels = (long) reader.getWidth(0) * reader.getHeight(0);
        if (pixels > settings.maxPixels()) {
          throw ApiException.badRequest("IMAGE_TOO_LARGE", "The image has too many pixels.");
        }
        BufferedImage decoded = reader.read(0);
        int orientation = png ? ExifOrientation.NORMAL : ExifOrientation.read(upload);
        BufferedImage result = normalise(decoded, orientation, png);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(result, png ? "png" : "jpeg", out);
        return new ProcessedImage(
            out.toByteArray(),
            png ? "image/png" : "image/jpeg",
            result.getWidth(),
            result.getHeight());
      } finally {
        reader.dispose();
      }
    } catch (IOException | IllegalArgumentException e) {
      throw unsupported();
    }
  }

  private BufferedImage normalise(BufferedImage source, int orientation, boolean alpha) {
    boolean swapsAxes = orientation >= 5;
    int width = swapsAxes ? source.getHeight() : source.getWidth();
    int height = swapsAxes ? source.getWidth() : source.getHeight();
    double scale = Math.min(1.0, (double) settings.maxEdge() / Math.max(width, height));
    int targetWidth = Math.max(1, (int) Math.round(width * scale));
    int targetHeight = Math.max(1, (int) Math.round(height * scale));

    BufferedImage target =
        new BufferedImage(
            targetWidth,
            targetHeight,
            alpha ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB);
    Graphics2D graphics = target.createGraphics();
    graphics.setRenderingHint(
        RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
    graphics.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
    AffineTransform transform = AffineTransform.getScaleInstance(scale, scale);
    transform.concatenate(orient(orientation, source.getWidth(), source.getHeight()));
    graphics.drawImage(source, transform, null);
    graphics.dispose();
    return target;
  }

  /** The eight EXIF orientations as matrices (x' = ax + cy + e, y' = bx + dy + f). */
  private static AffineTransform orient(int orientation, int w, int h) {
    return switch (orientation) {
      case 2 -> new AffineTransform(-1, 0, 0, 1, w, 0);
      case 3 -> new AffineTransform(-1, 0, 0, -1, w, h);
      case 4 -> new AffineTransform(1, 0, 0, -1, 0, h);
      case 5 -> new AffineTransform(0, 1, 1, 0, 0, 0);
      case 6 -> new AffineTransform(0, 1, -1, 0, h, 0);
      case 7 -> new AffineTransform(0, -1, -1, 0, h, w);
      case 8 -> new AffineTransform(0, -1, 1, 0, 0, w);
      default -> new AffineTransform();
    };
  }

  private static ApiException unsupported() {
    return new ApiException(
        HttpStatus.UNSUPPORTED_MEDIA_TYPE,
        "UNSUPPORTED_IMAGE",
        "Only JPEG and PNG images are supported.");
  }
}
