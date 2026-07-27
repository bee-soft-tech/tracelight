package io.beesofttech.tracelight;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.aop.aspectj.annotation.AspectJProxyFactory;

import static org.assertj.core.api.Assertions.assertThat;

class TraceAspectTest {

    /** A bean whose methods are wrapped in a manual trace by {@code @Trace}. */
    static class Job {
        @Trace("nightly-report")
        public void run() {
            Tracelight.hit("step");
        }

        @Trace
        public void namedByMethod() {
        }
    }

    private final ObjectMapper mapper = new ObjectMapper();
    private final GraphRegistry registry = new GraphRegistry();
    // Copy-on-write so framesOfType can iterate safely while the async pulse executor still appends.
    private final java.util.List<String> frames = new java.util.concurrent.CopyOnWriteArrayList<>();
    private final TracelightBroadcaster broadcaster = new TracelightBroadcaster(registry, 0, frames::add);
    private final DefaultTraceRecorder recorder = new DefaultTraceRecorder(registry, broadcaster);

    @AfterEach
    void tearDown() {
        TraceContext.clear();
        Tracelight.setRecorder(null);
    }

    private Job proxy() {
        Tracelight.setRecorder(recorder); // so Tracelight.hit inside the method attaches to the trace
        AspectJProxyFactory factory = new AspectJProxyFactory(new Job());
        factory.addAspect(new TraceAspect(recorder));
        return factory.getProxy();
    }

    /** Wait until at least {@code count} frames of {@code type} have arrived (async), or time out. */
    private void awaitType(String type, int count) throws InterruptedException {
        long deadline = System.currentTimeMillis() + 2000;
        while (framesOfType(type).size() < count && System.currentTimeMillis() < deadline) {
            Thread.sleep(5);
        }
    }

    private java.util.List<JsonNode> framesOfType(String type) {
        return frames.stream()
                .map(f -> {
                    try {
                        return mapper.readTree(f);
                    } catch (Exception e) {
                        throw new RuntimeException(e);
                    }
                })
                .filter(n -> type.equals(n.path("type").asText()))
                .toList();
    }

    @Test
    void opensAndClosesATraceAroundAnAnnotatedMethod() throws Exception {
        proxy().run();
        awaitType("close", 1); // close is the last frame — its arrival means all earlier frames are in

        var opens = framesOfType("open");
        assertThat(opens).hasSize(1);
        assertThat(opens.get(0).get("entry").asText()).isEqualTo("nightly-report");

        var closes = framesOfType("close");
        assertThat(closes).hasSize(1);
        assertThat(closes.get(0).get("from").asText()).isEqualTo("step");
        assertThat(closes.get(0).get("to").asText()).isEqualTo("nightly-report");
    }

    @Test
    void usesTheFullyQualifiedNameWhenTheAnnotationValueIsEmpty() throws Exception {
        proxy().namedByMethod();
        awaitType("open", 1);

        var opens = framesOfType("open");
        assertThat(opens).hasSize(1);
        assertThat(opens.get(0).get("entry").asText()).isEqualTo(Job.class.getName() + ".namedByMethod");
    }
}
