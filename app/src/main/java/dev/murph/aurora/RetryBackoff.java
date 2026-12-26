package dev.murph.aurora;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Retry schedule for slideshow photo loads. Pure Java.
 *
 * <p>Replaces the old fixed 4 s retry-forever loop: network failures back off
 * exponentially (4 s doubling to a 2 min cap) with ±25% jitter so a fleet of
 * launchers does not retry in lockstep, a {@code Retry-After} header is honored
 * (bounded, so a broken or hostile value cannot stall rotation for hours), and
 * a photo that is simply gone (404/410, undecodable, wrong content type) is
 * skipped quickly a few times before the schedule backs off as well — that
 * covers the case where every photo in the rotation is broken.
 */
final class RetryBackoff {
    enum FailureKind {
        /** This photo is unusable; the next one will probably work. */
        SKIP_PHOTO,
        /** Could not reach the server at all (offline, timeout, 5xx, ...). */
        NETWORK,
        /** Server asked us to slow down (429/503, maybe with Retry-After). */
        RATE_LIMITED
    }

    static final long BASE_MS = 4000L;
    static final long MAX_MS = 120000L;
    static final long SKIP_MS = 500L;
    static final int SKIP_LIMIT = 3;
    static final long MAX_RETRY_AFTER_MS = 30L * 60L * 1000L;

    private RetryBackoff() {}

    /** Exponential schedule without jitter: 4 s, 8 s, 16 s, ... capped. */
    static long nominalDelayMs(int consecutiveFailures) {
        int steps = Math.max(0, consecutiveFailures - 1);
        // Shift is clamped well before overflow; the cap applies anyway.
        long delay = BASE_MS << Math.min(steps, 10);
        return Math.min(delay, MAX_MS);
    }

    /**
     * Delay before the next load attempt.
     *
     * @param consecutiveFailures failures in a row, including this one (>= 1)
     * @param retryAfterMs parsed Retry-After, or -1 if absent/invalid
     * @param jitterFraction random value in [0, 1]; clamped if outside
     */
    static long delayMs(FailureKind kind, int consecutiveFailures,
                        long retryAfterMs, double jitterFraction) {
        if (kind == FailureKind.SKIP_PHOTO && consecutiveFailures <= SKIP_LIMIT) {
            return SKIP_MS;
        }
        int effectiveFailures = kind == FailureKind.SKIP_PHOTO
                ? consecutiveFailures - SKIP_LIMIT
                : consecutiveFailures;
        double jitter = Math.max(0.0, Math.min(1.0, jitterFraction));
        long jittered = Math.round(nominalDelayMs(effectiveFailures) * (0.75 + 0.5 * jitter));
        if (kind == FailureKind.RATE_LIMITED && retryAfterMs > 0) {
            // Honor the server's request; jitter must not shorten it.
            return Math.max(jittered, Math.min(retryAfterMs, MAX_RETRY_AFTER_MS));
        }
        return jittered;
    }

    /**
     * Parses a {@code Retry-After} header value (delay-seconds or HTTP-date).
     *
     * @return delay in ms, capped at {@link #MAX_RETRY_AFTER_MS},
     *         or -1 if the value is absent or unparsable
     */
    static long parseRetryAfterMs(String value, long nowMs) {
        if (value == null) return -1L;
        String trimmed = value.trim();
        if (trimmed.isEmpty()) return -1L;
        try {
            long seconds = Long.parseLong(trimmed);
            if (seconds < 0) return -1L;
            if (seconds > MAX_RETRY_AFTER_MS / 1000L) return MAX_RETRY_AFTER_MS;
            return seconds * 1000L;
        } catch (NumberFormatException notSeconds) {
            // Fall through to the HTTP-date form.
        }
        try {
            SimpleDateFormat format =
                    new SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss zzz", Locale.US);
            format.setTimeZone(TimeZone.getTimeZone("GMT"));
            format.setLenient(false);
            Date date = format.parse(trimmed);
            if (date == null) return -1L;
            long delay = date.getTime() - nowMs;
            if (delay <= 0) return 0L;
            return Math.min(delay, MAX_RETRY_AFTER_MS);
        } catch (ParseException e) {
            return -1L;
        }
    }
}
