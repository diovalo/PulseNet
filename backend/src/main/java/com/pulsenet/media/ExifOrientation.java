package com.pulsenet.media;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;

/**
 * Reads the EXIF orientation of a JPEG. Re-encoding drops EXIF data (including GPS positions), so
 * the rotation has to be applied to the pixels first or phone photos would appear sideways.
 */
final class ExifOrientation {

  static final int NORMAL = 1;
  private static final int SOI = 0xFFD8;
  private static final int APP1 = 0xFFE1;
  private static final int START_OF_SCAN = 0xFFDA;
  private static final int TAG_ORIENTATION = 0x0112;
  private static final int IFD_ENTRY_BYTES = 12;
  private static final byte[] EXIF_HEADER = "Exif\0\0".getBytes(StandardCharsets.US_ASCII);

  private ExifOrientation() {}

  static int read(byte[] jpeg) {
    try {
      ByteBuffer data = ByteBuffer.wrap(jpeg);
      if (Short.toUnsignedInt(data.getShort()) != SOI) {
        return NORMAL;
      }
      while (data.remaining() > 4) {
        int marker = Short.toUnsignedInt(data.getShort());
        int length = Short.toUnsignedInt(data.getShort()) - 2;
        if (marker == START_OF_SCAN || (marker & 0xFF00) != 0xFF00) {
          return NORMAL;
        }
        if (marker == APP1 && startsWithExif(data)) {
          return readTiff(data.slice(data.position() + EXIF_HEADER.length, length - 6));
        }
        data.position(data.position() + length);
      }
      return NORMAL;
    } catch (RuntimeException malformed) {
      return NORMAL; // Broken metadata must not reject an otherwise readable picture.
    }
  }

  private static boolean startsWithExif(ByteBuffer data) {
    for (int i = 0; i < EXIF_HEADER.length; i++) {
      if (data.get(data.position() + i) != EXIF_HEADER[i]) {
        return false;
      }
    }
    return true;
  }

  private static int readTiff(ByteBuffer tiff) {
    tiff.order(tiff.getShort(0) == 0x4949 ? ByteOrder.LITTLE_ENDIAN : ByteOrder.BIG_ENDIAN);
    int directory = tiff.getInt(4);
    int entries = Short.toUnsignedInt(tiff.getShort(directory));
    for (int i = 0; i < entries; i++) {
      int entry = directory + 2 + i * IFD_ENTRY_BYTES;
      if (Short.toUnsignedInt(tiff.getShort(entry)) == TAG_ORIENTATION) {
        int value = Short.toUnsignedInt(tiff.getShort(entry + 8));
        return value >= 1 && value <= 8 ? value : NORMAL;
      }
    }
    return NORMAL;
  }
}
