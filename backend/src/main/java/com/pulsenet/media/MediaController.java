package com.pulsenet.media;

import com.pulsenet.media.MediaService.MediaResponse;
import com.pulsenet.media.MediaService.StoredMedia;
import com.pulsenet.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.io.IOException;
import java.time.Duration;
import java.util.UUID;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/media")
@Tag(name = "Media")
public class MediaController {

  private final MediaService media;
  private final CurrentUser currentUser;

  public MediaController(MediaService media, CurrentUser currentUser) {
    this.media = media;
    this.currentUser = currentUser;
  }

  @Operation(summary = "Upload a JPEG or PNG (max. 5 MB) to attach to a post or profile")
  @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @ResponseStatus(HttpStatus.CREATED)
  public MediaResponse upload(@RequestPart("file") MultipartFile file) throws IOException {
    return media.upload(currentUser.id(), file.getBytes());
  }

  @Operation(summary = "Image bytes; immutable, cacheable for a year")
  @GetMapping("/{id}")
  public ResponseEntity<Resource> get(@PathVariable UUID id) {
    StoredMedia stored = media.open(id);
    return ResponseEntity.ok()
        .contentType(MediaType.parseMediaType(stored.contentType()))
        .contentLength(stored.size())
        .cacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable())
        .body(stored.resource());
  }
}
