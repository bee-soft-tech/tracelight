package io.beesofttech.tracelight;

/**
 * An open manual trace, returned by {@link Tracelight#trace(String)}. Close it (ideally with
 * try-with-resources) to end the trace:
 *
 * <pre>{@code
 * try (var scope = Tracelight.trace("nightly-report")) {
 *     Tracelight.hit("load");
 *     Tracelight.hit("aggregate");
 * }   // trace closed here, even if the body throws
 * }</pre>
 *
 * <p>{@link #close()} is idempotent and never throws, so it is safe in a try-with-resources.
 */
public final class TraceScope implements AutoCloseable {

    /** A scope that does nothing — returned when tracing is disabled or unwired. */
    public static final TraceScope NOOP = new TraceScope(() -> {});

    private final Runnable onClose;
    private boolean closed;

    public TraceScope(Runnable onClose) {
        this.onClose = onClose;
    }

    @Override
    public void close() {
        if (closed) {
            return;
        }
        closed = true;
        onClose.run();
    }
}
