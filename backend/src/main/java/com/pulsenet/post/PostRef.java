package com.pulsenet.post;

/** The few columns needed to decide whether and how a post may be interacted with. */
public record PostRef(
    long id, long authorId, String authorUsername, Long parentId, Long rootId, Long quoteOfId) {}
