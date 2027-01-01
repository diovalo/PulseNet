package com.pulsenet.media;

import com.pulsenet.exception.ApiException;
import java.time.Clock;
import java.time.Duration;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.Resource;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MediaService {

  private static final Logger log = LoggerFactory.getLogger(MediaService.class);
  private static final Duration ORPHAN_AGE = Duration.ofHours(24);

  private final MediaRepository repository;
  private final MediaStorage storage;
  private final ImageProcessor processor;
  private final Clock clock;

  public MediaService(
      MediaRepository repository, MediaStorage storage, ImageProcessor processor, Clock clock) {
    this.repository = repository;
    this.storage = storage;
    this.processor = processor;
    this.clock = clock;
  }

  /** Not transactional: decoding an image must not occupy a database connection. */
  public MediaResponse upload(long ownerId, byte[] bytes) {
    ProcessedImage image = processor.process(bytes);
    UUID id = UUID.randomUUID();
    String extension = image.contentType().equals("image/png") ? "png" : "jpg";
    String key = id.toString().substring(0, 2) + "/" + id + "." + extension;
    storage.write(key, image.bytes());
    try {
      Media media = repository.save(new Media(id, ownerId, key, image, clock.instant()));
      return new MediaResponse(id, MediaUrls.of(id), media.getWidth(), media.getHeight());
    } catch (RuntimeException e) {
      storage.delete(key);
      throw e;
    }
  }

  public StoredMedia open(UUID id) {
    Media media = repository.findById(id).orElseThrow(() -> ApiException.notFound("Media"));
    Resource resource = storage.read(media.getStorageKey());
    if (!resource.exists()) {
      throw ApiException.notFound("Media");
    }
    return new StoredMedia(resource, media.getContentType(), media.getSizeBytes());
  }

  public void requireOwned(long ownerId, Collection<UUID> ids) {
    if (!ids.isEmpty() && repository.countOwned(ownerId, ids) != new HashSet<>(ids).size()) {
      throw ApiException.badRequest("UNKNOWN_MEDIA", "An attached image does not exist.");
    }
  }

  @Scheduled(cron = "0 45 3 * * *")
  @Transactional
  public void deleteOrphans() {
    List<Media> orphans = repository.findOrphans(clock.instant().minus(ORPHAN_AGE));
    orphans.forEach(media -> storage.delete(media.getStorageKey()));
    repository.deleteAllInBatch(orphans);
    log.info("Deleted {} unused uploads", orphans.size());
  }

  public record MediaResponse(UUID id, String url, int width, int height) {}

  public record StoredMedia(Resource resource, String contentType, long size) {}
}
