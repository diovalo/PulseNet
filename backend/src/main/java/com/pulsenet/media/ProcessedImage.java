package com.pulsenet.media;

/** A decoded and re-encoded image that is safe to store and serve. */
public record ProcessedImage(byte[] bytes, String contentType, int width, int height) {}
