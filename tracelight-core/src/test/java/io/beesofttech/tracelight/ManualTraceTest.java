package io.beesofttech.tracelight;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ManualTraceTest {

    private final ObjectMapper mapper = new ObjectMapper();
    private final GraphRegistry registry = new GraphRegistry();
    private final CollectingSink sink = new CollectingSink();
    private final TracelightBroadcaster broadcaster = new TracelightBroadcaster(registry, 0, sink);
    private final DefaultTraceRecorder recorder = new DefaultTraceRecorder(registry, broadcaster);

    @AfterEach
    void tearDown() {
        TraceContext.clear();
        Tracelight.setRecorder(null);
    }

    private static final class CollectingSink implements MessageSink {
        // Copy-on-write so framesOfType can iterate safely while the async pulse executor still appends.
        final java.util.List<String> frames = new java.util.concurrent.CopyOnWriteArrayList<>();

        @Override
        public void broadcast(String json) {
            frames.add(json);
        }
    }

    /** Wait until at least {@code count} frames of {@code type} have arrived (async), or time out. */
    private void awaitType(String type, int count) throws InterruptedException {
        long deadline = System.currentTimeMillis() + 2000;
        while (framesOfType(type).size() < count && System.currentTimeMillis() < deadline) {
            Thread.sleep(5);
        }
    }

    private java.util.List<JsonNode> framesOfType(String type) {
        return sink.frames.stream()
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
    void opensAndClosesAManualTraceRootedAtTheGivenName() throws Exception {
        try (var scope = recorder.startTrace("nightly-report")) {
            recorder.hit("load");
            recorder.hit("aggregate");
        }
        awaitType("close", 1); // close is the last frame — its arrival means all earlier frames are in

        var opens = framesOfType("open");
        assertThat(opens).hasSize(1);
        assertThat(opens.get(0).get("entry").asText()).isEqualTo("nightly-report");

        var closes = framesOfType("close");
        assertThat(closes).hasSize(1);
        assertThat(closes.get(0).get("traceId").asText()).isEqualTo(opens.get(0).get("traceId").asText());
        assertThat(closes.get(0).get("from").asText()).isEqualTo("aggregate");
        assertThat(closes.get(0).get("to").asText()).isEqualTo("nightly-report");

        assertThat(registry.node("nightly-report").kind()).isEqualTo("entry");
        assertThat(registry.node("Return nightly-report").kind()).isEqualTo("entry");
    }

    @Test
    void restoresTheEnclosingContextWhenANestedManualTraceCloses() {
        try (var outer = recorder.startTrace("outer")) {
            var outerCtx = TraceContext.current();
            assertThat(outerCtx.currentNodeId()).isEqualTo("outer");

            try (var inner = recorder.startTrace("inner")) {
                assertThat(TraceContext.current().currentNodeId()).isEqualTo("inner");
            }
            // Inner closed → the outer context is restored, not cleared.
            assertThat(TraceContext.current()).isSameAs(outerCtx);
        }
        // Outer closed → nothing bound to the thread.
        assertThat(TraceContext.current()).isNull();
    }

    @Test
    void closeIsIdempotent() throws InterruptedException {
        var scope = recorder.startTrace("job");
        scope.close();
        awaitType("close", 1); // let the first close's frames settle before counting
        int n = sink.frames.size();
        scope.close(); // must not emit a second close
        Thread.sleep(50);
        assertThat(sink.frames.size()).isEqualTo(n);
    }

    @Test
    void facadeReturnsNoopScopeWhenNoRecorderIsWired() {
        Tracelight.setRecorder(null);
        try (var scope = Tracelight.trace("x")) {
            assertThat(scope).isSameAs(TraceScope.NOOP);
            Tracelight.hit("ignored"); // safe no-op with no context
        }
        assertThat(sink.frames).isEmpty();
    }
}
