package com.rateLimiting.strategy;

public interface RateLimiterStrategy {
    boolean allowRequest(String key, long timestampMillis);
}
