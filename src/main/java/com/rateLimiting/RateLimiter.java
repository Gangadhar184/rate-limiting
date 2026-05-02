package com.rateLimiting;

import com.rateLimiting.strategy.RateLimiterStrategy;

public class RateLimiter {
    private final RateLimiterStrategy strategy;
    public RateLimiter(RateLimiterStrategy strategy) {
        this.strategy = strategy;
    }
    public boolean allow(String key) {
        long now = System.currentTimeMillis();
        return strategy.allowRequest(key, now);
    }

    public boolean allow(String key, long timestampMillis) {
        return strategy.allowRequest(key, timestampMillis);
    }
}
