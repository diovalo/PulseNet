package com.pulsenet.post;

import com.pulsenet.user.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;

/**
 * A post, reply or quote. Engagement counters are not mapped: they are only changed by atomic SQL
 * increments, never by dirty checking.
 */
@Entity
@Table(name = "posts")
public class Post {

  /** allocationSize 1 keeps ids in creation order, which the feed cursor relies on. */
  @Id
  @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "timeline")
  @SequenceGenerator(name = "timeline", sequenceName = "timeline_id_seq", allocationSize = 1)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "author_id", updatable = false)
  private User author;

  @Column(nullable = false)
  private String content;

  @Column(updatable = false)
  private Long parentId;

  @Column(updatable = false)
  private Long rootId;

  @Column(updatable = false)
  private Long quoteOfId;

  @Column(nullable = false, updatable = false)
  private Instant createdAt;

  private Instant editedAt;

  @Column(insertable = false, updatable = false)
  private Instant deletedAt;

  /** Two concurrent edits: the second one fails with 409 instead of silently winning. */
  @Version private int version;

  protected Post() {}

  private Post(User author, String content, Instant now) {
    this.author = author;
    this.content = content;
    this.createdAt = now;
  }

  public static Post topLevel(User author, String content, Long quoteOfId, Instant now) {
    Post post = new Post(author, content, now);
    post.quoteOfId = quoteOfId;
    return post;
  }

  public static Post reply(User author, String content, PostRef parent, Instant now) {
    Post post = new Post(author, content, now);
    post.parentId = parent.id();
    post.rootId = parent.rootId() == null ? parent.id() : parent.rootId();
    return post;
  }

  public void edit(String content, Instant now) {
    this.content = content;
    this.editedAt = now;
  }

  /** The author's id is available without loading the lazy proxy. */
  public boolean isWrittenBy(long userId) {
    return author.getId() == userId;
  }

  public boolean isDeleted() {
    return deletedAt != null;
  }

  public PostRef toRef() {
    return new PostRef(id, author.getId(), author.getUsername(), parentId, rootId, quoteOfId);
  }

  public Long getId() {
    return id;
  }

  public User getAuthor() {
    return author;
  }

  public String getContent() {
    return content;
  }

  public Long getParentId() {
    return parentId;
  }

  public Long getRootId() {
    return rootId;
  }

  public Instant getEditedAt() {
    return editedAt;
  }
}
