package com.pulsenet.profile;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pulsenet.media.MediaService;
import com.pulsenet.support.IntegrationTest;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;

class ProfileApiIT extends IntegrationTest {

  @Autowired MediaService mediaService;

  private ResultActions upload(Account as, String name, byte[] bytes) throws Exception {
    return mvc.perform(
        multipart("/api/v1/media")
            .file(new MockMultipartFile("file", name, "image/png", bytes))
            .header("Authorization", "Bearer " + as.token()));
  }

  private static byte[] png() throws IOException {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    ImageIO.write(new BufferedImage(8, 8, BufferedImage.TYPE_INT_RGB), "png", out);
    return out.toByteArray();
  }

  @Test
  void editedProfileIsVisibleImmediatelyDespiteTheCache() throws Exception {
    Account account = register("edit");
    get("/users/" + account.username(), null).andExpect(jsonPath("$.bio").value(""));
    put(
            "/users/me",
            account,
            """
            {"displayName": "New Name", "bio": "Hello", "location": "Berlin", "website": "https://example.org"}
            """)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.displayName").value("New Name"))
        .andExpect(jsonPath("$.viewer.isMe").value(true));
    get("/users/" + account.username(), null)
        .andExpect(jsonPath("$.bio").value("Hello"))
        .andExpect(jsonPath("$.website").value("https://example.org"))
        .andExpect(jsonPath("$.viewer").doesNotExist())
        .andExpect(jsonPath("$.email").doesNotExist());
  }

  @Test
  void invalidProfileIsRejected() throws Exception {
    put(
            "/users/me",
            register("bad"),
            "{\"displayName\": \" \", \"website\": \"javascript:alert(1)\"}")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errors.displayName").exists())
        .andExpect(jsonPath("$.errors.website").exists());
  }

  @Test
  void profileNeedsLoginToChangeButNotToRead() throws Exception {
    put("/users/me", null, "{\"displayName\": \"X\"}").andExpect(status().isUnauthorized());
    get("/users/unknown_user", null).andExpect(status().isNotFound());
  }

  @Test
  void avatarUploadServeAndRemove() throws Exception {
    Account account = register("avatar");
    String id =
        json(upload(account, "../../evil.png", png()).andExpect(status().isCreated()), "$.id");
    put("/users/me/avatar", account, "{\"mediaId\": \"%s\"}".formatted(id))
        .andExpect(jsonPath("$.avatarUrl").value("/api/v1/media/" + id));
    put("/users/me/cover", account, "{\"mediaId\": \"%s\"}".formatted(id))
        .andExpect(jsonPath("$.coverUrl").value("/api/v1/media/" + id));
    get("/media/" + id, null)
        .andExpect(status().isOk())
        .andExpect(content().contentType("image/png"))
        .andExpect(header().string("X-Content-Type-Options", "nosniff"))
        .andExpect(
            header().string("Cache-Control", org.hamcrest.Matchers.containsString("immutable")));
    delete("/users/me/avatar", account).andExpect(jsonPath("$.avatarUrl").doesNotExist());
    delete("/users/me/cover", account).andExpect(jsonPath("$.coverUrl").doesNotExist());
  }

  @Test
  void foreignMediaCannotBeUsed() throws Exception {
    String id = json(upload(register("owner"), "a.png", png()), "$.id");
    put("/users/me/avatar", register("thief"), "{\"mediaId\": \"%s\"}".formatted(id))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("UNKNOWN_MEDIA"));
  }

  @Test
  void fakeImageIsRejectedWhateverItsDeclaredType() throws Exception {
    upload(register("fake"), "photo.png", "<html>".getBytes())
        .andExpect(status().isUnsupportedMediaType())
        .andExpect(jsonPath("$.code").value("UNSUPPORTED_IMAGE"));
  }

  @Test
  void onlyUnusedOldUploadsAreCleanedUp() throws Exception {
    Account account = register("orphan");
    String used = json(upload(account, "a.png", png()), "$.id");
    String unused = json(upload(account, "b.png", png()), "$.id");
    String recent = json(upload(account, "c.png", png()), "$.id");
    put("/users/me/avatar", account, "{\"mediaId\": \"%s\"}".formatted(used));
    jdbc.update(
        "UPDATE media SET created_at = now() - interval '2 days' WHERE id::text IN (?, ?)",
        used,
        unused);
    mediaService.deleteOrphans();
    get("/media/" + used, null).andExpect(status().isOk());
    get("/media/" + recent, null).andExpect(status().isOk());
    get("/media/" + unused, null).andExpect(status().isNotFound());
  }

  @Test
  void postCanCarryDescribedImages() throws Exception {
    Account account = register("media");
    String id = json(upload(account, "a.png", png()), "$.id");
    String body =
        "{\"content\": \"\", \"media\": [{\"mediaId\": \"%s\", \"altText\": \"A black square\"}]}"
            .formatted(id);
    long post = id(post("/posts", account, body).andExpect(status().isCreated()));
    get("/posts/" + post, null)
        .andExpect(jsonPath("$.media", hasSize(1)))
        .andExpect(jsonPath("$.media[0].altText").value("A black square"));
    // The same upload cannot be attached twice.
    post("/posts", account, body).andExpect(status().isConflict());
    assertThat(count("SELECT count(*) FROM posts WHERE author_id = ?", account.id())).isEqualTo(1);
  }
}
