package com.rateLimiting.strategy;

import java.lang.reflect.Field;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;

import com.rateLimiting.model.FixedWindowState;

class FixedWindowStrategyTest {

    @Test
    void constructorShouldRejectNonPositiveLimit() {
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> new FixedWindowStrategy(0, 1_000)
        );

        assertEquals("limit must be > 0", exception.getMessage());
    }

    @Test
    void constructorShouldRejectNonPositiveWindowSize() {
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> new FixedWindowStrategy(1, 0)
        );

        assertEquals("windowSizeMillis must be > 0", exception.getMessage());
    }

    @Test
    void allowRequestShouldRejectNullKey() {
        FixedWindowStrategy strategy = new FixedWindowStrategy(2, 1_000);

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> strategy.allowRequest(null, 0)
        );

        assertEquals("key cannot be null", exception.getMessage());
    }

    @Test
    void shouldAllowRequestsUpToLimitAndRejectBeyondLimitInSameWindow() {
        FixedWindowStrategy strategy = new FixedWindowStrategy(2, 1_000);

        assertTrue(strategy.allowRequest("user-1", 100));
        assertTrue(strategy.allowRequest("user-1", 999));
        assertFalse(strategy.allowRequest("user-1", 999));
    }

    @Test
    void shouldResetCounterWhenRequestMovesToNextWindow() {
        FixedWindowStrategy strategy = new FixedWindowStrategy(2, 1_000);

        assertTrue(strategy.allowRequest("user-1", 0));
        assertTrue(strategy.allowRequest("user-1", 999));
        assertFalse(strategy.allowRequest("user-1", 999));

        assertTrue(strategy.allowRequest("user-1", 1_000));
        assertTrue(strategy.allowRequest("user-1", 1_999));
        assertFalse(strategy.allowRequest("user-1", 1_999));
    }

    @Test
    void shouldTreatExactWindowBoundaryAsNewWindow() {
        FixedWindowStrategy strategy = new FixedWindowStrategy(1, 1_000);

        assertTrue(strategy.allowRequest("user-1", 999));
        assertTrue(strategy.allowRequest("user-1", 1_000));
        assertFalse(strategy.allowRequest("user-1", 1_000));
    }

    @Test
    void shouldTrackEachKeyIndependently() {
        FixedWindowStrategy strategy = new FixedWindowStrategy(1, 1_000);

        assertTrue(strategy.allowRequest("user-1", 100));
        assertFalse(strategy.allowRequest("user-1", 200));

        assertTrue(strategy.allowRequest("user-2", 200));
        assertFalse(strategy.allowRequest("user-2", 300));
    }

    @Test
    void shouldClampNegativeTimestampsToEpochWindow() {
        FixedWindowStrategy strategy = new FixedWindowStrategy(2, 1_000);

        assertTrue(strategy.allowRequest("user-1", -10));
        assertTrue(strategy.allowRequest("user-1", 999));
        assertFalse(strategy.allowRequest("user-1", 999));
        assertTrue(strategy.allowRequest("user-1", 1_000));
    }

    @Test
    void shouldTreatBackwardClockSkewAsCurrentWindowAndConsumeRemainingQuota() {
        FixedWindowStrategy strategy = new FixedWindowStrategy(2, 1_000);

        assertTrue(strategy.allowRequest("user-1", 2_000));
        assertTrue(strategy.allowRequest("user-1", 1_000));
        assertFalse(strategy.allowRequest("user-1", 1_000));

        FixedWindowState state = readStore(strategy).get("user-1");
        assertEquals(2, state.windowId());
        assertEquals(2, state.count());
    }

    @Test
    void shouldRejectBackwardClockSkewRequestAfterQuotaIsAlreadyExhausted() {
        FixedWindowStrategy strategy = new FixedWindowStrategy(2, 1_000);

        assertTrue(strategy.allowRequest("user-1", 2_000));
        assertTrue(strategy.allowRequest("user-1", 2_100));
        assertFalse(strategy.allowRequest("user-1", 1_000));

        FixedWindowState state = readStore(strategy).get("user-1");
        assertEquals(2, state.windowId());
        assertEquals(2, state.count());
    }

    @Test
    void shouldEvictOnlyWhenIdleWindowDifferenceExceedsThreshold() {
        FixedWindowStrategy strategy = new FixedWindowStrategy(1, 1_000, 2, 10);

        assertTrue(strategy.allowRequest("stale", 0));
        assertTrue(strategy.allowRequest("trigger-1", 2_000));
        assertTrue(readStore(strategy).containsKey("stale"));

        assertTrue(strategy.allowRequest("trigger-2", 3_000));
        assertFalse(readStore(strategy).containsKey("stale"));
    }

    @SuppressWarnings("unchecked")
    private static Map<String, FixedWindowState> readStore(FixedWindowStrategy strategy) {
        try {
            Field storeField = FixedWindowStrategy.class.getDeclaredField("store");
            storeField.setAccessible(true);
            return (Map<String, FixedWindowState>) storeField.get(strategy);
        } catch (ReflectiveOperationException exception) {
            throw new AssertionError("Unable to inspect FixedWindowStrategy store", exception);
        }
    }
}