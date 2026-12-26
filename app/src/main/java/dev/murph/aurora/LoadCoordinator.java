package dev.murph.aurora;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Pure-Java coordination for single-flight loaders (AppRepository,
 * WeatherService): dedupes repeated loads while work is in flight, makes
 * load-after-close a clean rejection instead of a
 * RejectedExecutionException, and ensures a completion that arrives after
 * close (or with a stale token) delivers to nobody.
 *
 * <p>Two joining modes:
 * <ul>
 *   <li>{@link #beginCurrent} — the callback joins the in-flight run and
 *       receives its result (weather fetch: every waiter wants the same
 *       fresh value).</li>
 *   <li>{@link #beginNext} — the callback is coalesced into exactly one
 *       rerun after the in-flight run (app scan: a load requested mid-scan,
 *       e.g. after a package change, must not be answered with a result
 *       that predates the request, but repeated requests still collapse
 *       into a single extra scan instead of queueing unboundedly).</li>
 * </ul>
 */
final class LoadCoordinator<C> {
    static final class Result<C> {
        final List<C> callbacks;
        /** Token for the coalesced rerun, or 0 if none is needed. */
        final int rerunToken;

        Result(List<C> callbacks, int rerunToken) {
            this.callbacks = callbacks;
            this.rerunToken = rerunToken;
        }
    }

    private boolean closed;
    private int nextToken = 1;
    private int inFlightToken;
    private List<C> current = new ArrayList<>();
    private List<C> next = new ArrayList<>();

    /**
     * Registers a callback for the in-flight run, starting one if needed.
     *
     * @return a positive token if the caller must start the work, 0 if the
     *         callback joined work already in flight, -1 if closed
     */
    synchronized int beginCurrent(C callback) {
        if (closed) return -1;
        if (inFlightToken != 0) {
            current.add(callback);
            return 0;
        }
        inFlightToken = nextToken++;
        current.add(callback);
        return inFlightToken;
    }

    /**
     * Registers a callback for a fresh run: starts one if idle, otherwise
     * coalesces into a single rerun after the in-flight run.
     *
     * @return a positive token if the caller must start the work, 0 if the
     *         callback was coalesced into the rerun, -1 if closed
     */
    synchronized int beginNext(C callback) {
        if (closed) return -1;
        if (inFlightToken != 0) {
            next.add(callback);
            return 0;
        }
        inFlightToken = nextToken++;
        current.add(callback);
        return inFlightToken;
    }

    /**
     * Completes the run identified by {@code token}. Stale tokens and
     * completions after close deliver to nobody and start no rerun.
     */
    synchronized Result<C> complete(int token) {
        if (closed || token == 0 || token != inFlightToken) {
            return new Result<>(Collections.emptyList(), 0);
        }
        List<C> deliver = current;
        current = new ArrayList<>();
        int rerunToken = 0;
        if (!next.isEmpty()) {
            current = next;
            next = new ArrayList<>();
            inFlightToken = nextToken++;
            rerunToken = inFlightToken;
        } else {
            inFlightToken = 0;
        }
        return new Result<>(deliver, rerunToken);
    }

    synchronized void close() {
        closed = true;
        inFlightToken = 0;
        current = new ArrayList<>();
        next = new ArrayList<>();
    }

    synchronized boolean isClosed() {
        return closed;
    }

    synchronized boolean isCurrent(int token) {
        return !closed && token != 0 && token == inFlightToken;
    }

    synchronized boolean isInFlight() {
        return !closed && inFlightToken != 0;
    }
}
