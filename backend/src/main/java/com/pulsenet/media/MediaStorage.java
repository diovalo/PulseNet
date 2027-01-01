package com.pulsenet.media;

import com.pulsenet.config.PulseNetProperties;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Pattern;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;

/** Stores files under server-generated names inside one directory. */
@Component
public class MediaStorage {

  private static final Pattern KEY = Pattern.compile("[0-9a-f]{2}/[0-9a-f-]{36}\\.(jpg|png)");

  private final Path root;

  public MediaStorage(PulseNetProperties properties) {
    this.root = properties.media().directory().toAbsolutePath().normalize();
  }

  public void write(String key, byte[] bytes) {
    try {
      Path target = resolve(key);
      Files.createDirectories(target.getParent());
      Files.write(target, bytes);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  public Resource read(String key) {
    return new FileSystemResource(resolve(key));
  }

  public void delete(String key) {
    try {
      Files.deleteIfExists(resolve(key));
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private Path resolve(String key) {
    if (!KEY.matcher(key).matches()) {
      throw new IllegalArgumentException("Illegal storage key");
    }
    return root.resolve(key);
  }
}
