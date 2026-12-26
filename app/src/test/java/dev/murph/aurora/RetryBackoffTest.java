package dev.murph.aurora;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class RetryBackoffTest {
    @Test
    public void nominalDelayDoublesAndCaps() {
        assertEquals(4000L, RetryBackoff.nominalDelayMs(1));
        assertEquals(8000L, RetryBackoff.nominalDelayMs(2));
        assertEquals(16000L, RetryBackoff.nominalDelayMs(3));
        assertEquals(32000L, RetryBackoff.nominalDelayMs(4));
        assertEquals(64000L, RetryBackoff.nominalDelayMs(5));
        assertEquals(RetryBackoff.MAX_MS, RetryBackoff.nominalDelayMs(6));
        assertEquals(RetryBackoff.MAX_MS, RetryBackoff.nominalDelayMs(100));
        assertEquals(4000L, RetryBackoff.nominalDelayMs(0));
        assertEquals(4000L, RetryBackoff.nominalDelayMs(-3));
    }

    @Test
    public void jitterStaysWithinPlusMinusQuarter() {
        for (double j : new double[]{-1.0, 0.0, 0.25, 0.5, 0.99, 1.0, 2.0}) {
            long d = RetryBackoff.delayMs(RetryBackoff.FailureKind.NETWORK, 3, -1L, j);
            assertTrue("jitter " + j + " -> " + d, d >= 12000L && d <= 20000L);
        }
        // Midpoint jitter reproduces the nominal delay.
        assertEquals(16000L,
                RetryBackoff.delayMs(RetryBackoff.FailureKind.NETWORK, 3, -1L, 0.5));
    }

    @Test
    public void skippedPhotosAreFastAtFirstThenBackOff() {
        for (int failures = 1; failures <= RetryBackoff.SKIP_LIMIT; failures++) {
            assertEquals(RetryBackoff.SKIP_MS, RetryBackoff.delayMs(
                    RetryBackoff.FailureKind.SKIP_PHOTO, failures, -1L, 0.5));
        }
        // Once skipping stops helping (e.g. every photo is gone), back off.
        assertEquals(4000L, RetryBackoff.delayMs(
                RetryBackoff.FailureKind.SKIP_PHOTO, RetryBackoff.SKIP_LIMIT + 1, -1L, 0.5));
        assertEquals(8000L, RetryBackoff.delayMs(
                RetryBackoff.FailureKind.SKIP_PHOTO, RetryBackoff.SKIP_LIMIT + 2, -1L, 0.5));
    }

    @Test
    public void retryAfterIsHonoredButBounded() {
        // Longer than the jittered backoff: Retry-After wins, jitter does not shorten it.
        assertEquals(60000L, RetryBackoff.delayMs(
                RetryBackoff.FailureKind.RATE_LIMITED, 1, 60000L, 0.0));
        // Shorter than the backoff: the backoff wins.
        assertEquals(16000L, RetryBackoff.delayMs(
                RetryBackoff.FailureKind.RATE_LIMITED, 3, 1000L, 0.5));
        // Absurd values are capped so rotation cannot stall for hours.
        assertEquals(RetryBackoff.MAX_RETRY_AFTER_MS, RetryBackoff.delayMs(
                RetryBackoff.FailureKind.RATE_LIMITED, 1, Long.MAX_VALUE / 2, 0.5));
        // Missing/invalid header falls back to plain backoff.
        assertEquals(4000L, RetryBackoff.delayMs(
                RetryBackoff.FailureKind.RATE_LIMITED, 1, -1L, 0.5));
    }

    @Test
    public void parsesRetryAfterSeconds() {
        assertEquals(30000L, RetryBackoff.parseRetryAfterMs("30", 0L));
        assertEquals(0L, RetryBackoff.parseRetryAfterMs("0", 0L));
        assertEquals(5000L, RetryBackoff.parseRetryAfterMs(" 5 ", 0L));
        assertEquals(RetryBackoff.MAX_RETRY_AFTER_MS,
                RetryBackoff.parseRetryAfterMs("999999999", 0L));
        assertEquals(-1L, RetryBackoff.parseRetryAfterMs(null, 0L));
        assertEquals(-1L, RetryBackoff.parseRetryAfterMs("", 0L));
        assertEquals(-1L, RetryBackoff.parseRetryAfterMs("-5", 0L));
        assertEquals(-1L, RetryBackoff.parseRetryAfterMs("soon", 0L));
    }

    @Test
    public void parsesRetryAfterHttpDate() {
        // Wed, 21 Oct 2015 07:28:00 GMT == 1445412480000 ms.
        long now = 1445412480000L - 45000L;
        assertEquals(45000L, RetryBackoff.parseRetryAfterMs(
                "Wed, 21 Oct 2015 07:28:00 GMT", now));
        // A date in the past means retry now, not a negative delay.
        assertEquals(0L, RetryBackoff.parseRetryAfterMs(
                "Wed, 21 Oct 2015 07:28:00 GMT", 1445412480000L + 1000L));
    }
}
