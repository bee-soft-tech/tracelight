package io.beesofttech.tracelight;

/** Records a hit on a named point. Implemented by {@link DefaultTraceRecorder}. */
public interface TraceRecorder {
    void hit(String name);

    /** Records an exception thrown at the current point, as a red error node on the graph. */
    void error(Throwable t);

    /**
     * Opens a manual trace rooted at an entry node named {@code name}, for code that isn't an HTTP
     * request (a scheduled job, a queue consumer, any method). Returns a {@link TraceScope} whose
     * {@link TraceScope#close()} ends the trace. The default is a no-op so alternative recorders and
     * a disabled Tracelight stay safe.
     */
    default TraceScope startTrace(String name) {
        return TraceScope.NOOP;
    }
}
