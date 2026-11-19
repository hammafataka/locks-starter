package dev.mfataka.locks.core.utils;

import static org.junit.jupiter.api.Assertions.*;

import java.time.Instant;

import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;


class LockerUtilsTest {

    /**
     * Core regression: the replacement must match the JVM's canonical
     * epoch-second clock. If these ever diverge, the method no longer
     * produces a value equivalent to {@code UNIX_TIMESTAMP()}.
     */
    @RepeatedTest(5)
    void shouldEqualInstantEpochSecond() {
        long actual = LockerUtils.currentUnixTimeSeconds();
        long expected = Instant.now().getEpochSecond();

        assertEquals(expected, actual,
                () -> "currentUnixTimeSeconds()=" + actual
                      + " but UNIX_TIMESTAMP equivalent is " + expected
                      + " (delta=" + Math.abs(actual - expected) + "s)");
    }

    /**
     * Sanity: the value must be a plausible 2025+ Unix timestamp in seconds
     * (not milliseconds, not zero, not negative).
     */
    @Test
    void shouldBeInReasonableRange() {
        long v = LockerUtils.currentUnixTimeSeconds();
        long jan2025 = 1_735_689_600L; // 2025-01-01T00:00:00Z

        assertTrue(v > jan2025,
                () -> "Expected epoch SECONDS after 2025, got " + v
                      + ". If this is ~" + (v / 1_000_000_000L)
                      + " billion, you're returning milliseconds instead of seconds.");
    }
}
