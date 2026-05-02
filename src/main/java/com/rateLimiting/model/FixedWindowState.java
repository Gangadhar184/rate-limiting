package com.rateLimiting.model;

public record FixedWindowState(long windowId, int count) {
}
