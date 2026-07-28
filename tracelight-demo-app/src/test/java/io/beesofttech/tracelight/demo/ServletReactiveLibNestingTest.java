package io.beesofttech.tracelight.demo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import io.beesofttech.tracelight.GraphRegistry;
import java.time.Duration;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;

/**
 * Characterization test for the reported case: a pure servlet MVC app whose {@code @Trace} request
 * nests a "third-party" {@code @Trace} (from {@code tracelight-demo-lib}) that uses Reactor
 * internally and {@code .block()}s in place. Pins the actually observed graph: the library merges
 * into the request as one continuous flow — edge into its entry, its operator hits chained after
 * that entry, and the request continuing from the library's last node once it returns.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ServletReactiveLibNestingTest {

    @Autowired TestRestTemplate rest;
    @Autowired GraphRegistry registry;

    @Test
    void reactiveLibTraceNestsIntoTheServletRequestFlow() {
        // A premium US order runs the full happy path, including the nested loyalty trace.
        rest.postForEntity("/order", new Order(120, true, "US"), Map.class);

        await().atMost(Duration.ofSeconds(2)).untilAsserted(() -> {
            // The reactive-internals library merged into the request: edge into its @Trace entry.
            assertThat(registry.edge("ship-us->loyalty-points")).isNotNull();
            // Its own operator hits chained after the module entry (not leaked onto the parent).
            assertThat(registry.edge("loyalty-points->check-tier")).isNotNull();
            assertThat(registry.edge("check-tier->premium-bonus")).isNotNull();
            assertThat(registry.edge("premium-bonus->accrue")).isNotNull();
            // Flat/merge: after the library returns, the request continues from its last node
            // (accrue), one continuous flow — not from the pre-nesting node.
            assertThat(registry.edge("accrue->confirmation")).isNotNull();
            assertThat(registry.edge("ship-us->confirmation")).isNull();
            // The library entry is an entry node even though reached from the request.
            assertThat(registry.node("loyalty-points").kind()).isEqualTo("entry");
        });
    }
}
