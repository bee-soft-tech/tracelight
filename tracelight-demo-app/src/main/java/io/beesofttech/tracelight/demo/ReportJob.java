package io.beesofttech.tracelight.demo;

import io.beesofttech.tracelight.Trace;
import io.beesofttech.tracelight.Tracelight;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.concurrent.ThreadLocalRandom;

/**
 * A non-HTTP background job, traced with {@link Trace} so it appears on the graph as its own flow —
 * proof that Tracelight isn't limited to web requests. {@code @Trace} opens a manual trace around the
 * whole method; it works here because Spring invokes {@code @Scheduled} methods through the proxy.
 *
 * <p>For code that isn't a Spring bean method invoked through the proxy — or to trace only part of a
 * method, or without Spring at all — use the programmatic scope instead:
 *
 * <pre>{@code
 * try (var scope = Tracelight.trace("nightly-report")) {
 *     Tracelight.hit("load-orders");
 *     Tracelight.hit("aggregate");
 * }
 * }</pre>
 */
@Component
public class ReportJob {

    @Scheduled(fixedRate = 4000)
    @Trace("nightly-report")
    public void run() {
        Tracelight.hit("load-orders");
        work();
        Tracelight.hit("aggregate");
        work();
        if (ThreadLocalRandom.current().nextInt(5) == 0) {
            Tracelight.hit("no-data"); // some runs find nothing to publish
            return;
        }
        Tracelight.hit("publish");
        work();
    }

    /** Small randomized delay so the job's hops are visible in real time. */
    private static void work() {
        try {
            Thread.sleep(ThreadLocalRandom.current().nextInt(20, 80));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
