package com.pulsenet.profile;

import com.pulsenet.common.cache.CacheInvalidator;
import com.pulsenet.common.cache.CacheNames;
import com.pulsenet.exception.ApiException;
import com.pulsenet.media.MediaService;
import com.pulsenet.profile.ProfileDtos.ProfileResponse;
import com.pulsenet.profile.ProfileDtos.Relationship;
import com.pulsenet.profile.ProfileDtos.UpdateProfileRequest;
import com.pulsenet.user.User;
import com.pulsenet.user.UserRepository;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.Consumer;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class ProfileService {

  private final PublicProfileCache publicProfiles;
  private final ProfileQueries queries;
  private final ProfileRepository profiles;
  private final UserRepository users;
  private final MediaService media;
  private final CacheInvalidator invalidator;
  private final TransactionTemplate transaction;

  public ProfileService(
      PublicProfileCache publicProfiles,
      ProfileQueries queries,
      ProfileRepository profiles,
      UserRepository users,
      MediaService media,
      CacheInvalidator invalidator,
      TransactionTemplate transaction) {
    this.publicProfiles = publicProfiles;
    this.queries = queries;
    this.profiles = profiles;
    this.users = users;
    this.media = media;
    this.invalidator = invalidator;
    this.transaction = transaction;
  }

  /** Shared cached part plus the viewer's relationship, which is always read fresh. */
  public ProfileResponse view(String username, Long viewerId) {
    PublicProfile profile = requirePublic(username);
    if (viewerId == null) {
      return new ProfileResponse(profile, null);
    }
    if (viewerId == profile.id()) {
      return new ProfileResponse(profile, Relationship.SELF);
    }
    Relationship relationship =
        queries
            .findRelationship(viewerId, profile.id())
            .orElseThrow(() -> ApiException.notFound("User"));
    return new ProfileResponse(profile, relationship);
  }

  /** Resolves a user name for list endpoints, applying the same visibility rule as the profile. */
  public PublicProfile requireVisible(String username, Long viewerId) {
    return view(username, viewerId).profile();
  }

  public ProfileResponse update(long userId, UpdateProfileRequest request) {
    return change(
        userId,
        profile ->
            profile.edit(
                request.displayName(), request.bio(), request.location(), request.website()));
  }

  public ProfileResponse changeAvatar(long userId, UUID mediaId) {
    requireOwned(userId, mediaId);
    return change(userId, profile -> profile.changeAvatar(mediaId));
  }

  public ProfileResponse changeCover(long userId, UUID mediaId) {
    requireOwned(userId, mediaId);
    return change(userId, profile -> profile.changeCover(mediaId));
  }

  /** The commit (and with it the eviction) happens before the fresh profile is read back. */
  private ProfileResponse change(long userId, Consumer<Profile> edit) {
    String username =
        transaction.execute(status -> {
          User user = users.findById(userId).orElseThrow(() -> ApiException.notFound("User"));
          Profile profile =
              profiles.findById(userId).orElseThrow(() -> ApiException.notFound("Profile"));
          edit.accept(profile);
          invalidator.evict(CacheNames.PROFILES, user.getUsername());
          return user.getUsername();
        });
    return view(username, userId);
  }

  private void requireOwned(long userId, UUID mediaId) {
    if (mediaId != null) {
      media.requireOwned(userId, List.of(mediaId));
    }
  }

  private PublicProfile requirePublic(String username) {
    PublicProfile profile = publicProfiles.find(username.toLowerCase(Locale.ROOT));
    if (profile == null) {
      throw ApiException.notFound("User");
    }
    return profile;
  }
}
