package com.rateLimiting.strategy;

import java.util.concurrent.ConcurrentHashMap;

import com.rateLimiting.model.FixedWindowState;

public class FixedWindowStrategy implements RateLimiterStrategy{

    private final int limit;
    private final long windowSizeMillis;

    //key -> state
    private final ConcurrentHashMap<String, FixedWindowState> store = new ConcurrentHashMap<>();

    private final int maxIdleWindows; //how mnay past windows to tolerate before evict
    private final int cleanUpSampleSize;// entries to scan

    public FixedWindowStrategy(int limit, long windowSizeMillis) {
        this(limit, windowSizeMillis, 2,16);
    }
    public FixedWindowStrategy(int limit, long windowSizeMillis, int maxIdleWindows, int cleanUpSampleSize) {
        if(limit <= 0) throw new IllegalArgumentException("limit must be > 0");
        if(windowSizeMillis <= 0) throw new IllegalArgumentException("windowSizeMillis must be > 0");
        this.limit = limit;
        this.windowSizeMillis = windowSizeMillis;
        this.maxIdleWindows = maxIdleWindows;
        this.cleanUpSampleSize = cleanUpSampleSize;
    }

    @Override
    public boolean allowRequest(String key, long timestampMillis) {

        if (key == null) throw new IllegalArgumentException("key cannot be null");
        if (timestampMillis < 0) timestampMillis = 0;
        final long windowId = timestampMillis / windowSizeMillis;
        FixedWindowState state = store.compute(key, (k, oldState) -> {

            //first request for this key
            if(oldState == null){
                return new FixedWindowState(windowId, 1);
            }

            //time moved backward(rare: clock skew)
            //strategy: treat as same window (dont reset)
            if (windowId < oldState.windowId()) {
                if (oldState.count() < limit) {
                    return new FixedWindowState(oldState.windowId(), oldState.count() +1);
                }
                return oldState;
            }
            //new window -> reset counter
            if (windowId > oldState.windowId()) {
                return new FixedWindowState(windowId,1);
            }
            //same window
            if (oldState.count() < limit) {
                return new FixedWindowState(windowId, oldState.count() +1 );
            }
            // limit exceeded -> dont increment
            return oldState;
        });

        maybeCleanup(windowId);
        return state.count() <= limit;
    }

    //evict stale keys to avoid unbounded growth, scans a small subset each call
    private void maybeCleanup(long currentWindowId) {
        int scanned = 0;
        for (var entry : store.entrySet()) {
            if (scanned++ >= cleanUpSampleSize) break;
            FixedWindowState s = entry.getValue();
            if (currentWindowId - s.windowId() > maxIdleWindows) {
                store.remove(entry.getKey(), s);
            }
        }
    }
}
