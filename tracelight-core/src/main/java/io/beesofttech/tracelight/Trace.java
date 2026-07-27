package io.beesofttech.tracelight;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Opens a manual {@linkplain Tracelight#trace(String) trace} around a whole method — for code that
 * isn't an HTTP request, such as a scheduled job:
 *
 * <pre>{@code
 * @Scheduled(fixedRate = 60_000)
 * @Trace("nightly-report")
 * public void nightlyReport() {
 *     Tracelight.hit("load");
 *     Tracelight.hit("aggregate");
 * }
 * }</pre>
 *
 * <p>The trace is rooted at an entry node named {@link #value()} (required — you name your own
 * nodes, so you control uniqueness), and closes when the method returns (or throws). Applied via
 * Spring AOP, so it only fires on
 * <b>Spring-managed bean methods invoked through the proxy</b> — not on self-invocation, private
 * methods, or outside Spring. For those, or to trace only part of a method, use the programmatic
 * {@link Tracelight#trace(String)} scope instead.
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface Trace {
    /** Required entry-node name for the trace. You name your own nodes, so you own their uniqueness. */
    String value();
}
