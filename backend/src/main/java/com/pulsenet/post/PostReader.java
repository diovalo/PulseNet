package com.pulsenet.post;

import com.pulsenet.exception.ApiException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;

/** Turns ids into responses. Used by every endpoint that returns posts. */
@Service
public class PostReader {

  private final PostQueries queries;
  private final PostCoreCache cache;

  public PostReader(PostQueries queries, PostCoreCache cache) {
    this.queries = queries;
    this.cache = cache;
  }

  /** Entry of a list; {@code repostedBy} is null for ordinary posts. */
  public record Entry(long postId, PostCore.Author repostedBy) {
    public static Entry of(long postId) {
      return new Entry(postId, null);
    }
  }

  public PostResponse one(long postId, Long viewerId) {
    PostCore core = cache.find(postId);
    if (core == null) {
      throw ApiException.notFound("Post");
    }
    ViewerState viewer = queries.loadViewerState(viewerId, List.of(core));
    if (viewer.hiddenAuthors().contains(core.author().id())) {
      throw ApiException.notFound("Post");
    }
    return PostResponse.of(core, viewer, null);
  }

  public List<PostResponse> byIds(List<Long> ids, Long viewerId) {
    return entries(ids.stream().map(Entry::of).toList(), viewerId);
  }

  public List<PostResponse> entries(List<Entry> entries, Long viewerId) {
    Set<Long> ids = new LinkedHashSet<>();
    entries.forEach(entry -> ids.add(entry.postId()));
    Map<Long, PostCore> cores = queries.loadCores(ids);
    ViewerState viewer = queries.loadViewerState(viewerId, cores.values());
    List<PostResponse> result = new ArrayList<>(entries.size());
    for (Entry entry : entries) {
      PostCore core = cores.get(entry.postId());
      if (core != null) {
        result.add(PostResponse.of(core, viewer, entry.repostedBy()));
      }
    }
    return result;
  }
}
