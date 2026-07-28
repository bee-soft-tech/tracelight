package io.beesofttech.tracelight;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/**
 * A {@code @Trace}/{@link Tracelight#trace(String)} that runs inside an already-active trace merges
 * into the parent flow as one continuous graph: an edge {@code parent-node -> module-entry}, the
 * module's steps chained after it, and — on return — the caller resuming from the module's last node
 * (not from where it was before the call). A {@code @Trace} baked into a shipped JAR cannot be
 * rewritten to {@code @TracePoint} by the consumer, so the library must behave sensibly when its
 * entrypoint is reached from another trace.
 */
class NestedTraceTest {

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
        final java.util.List<String> frames = new java.util.concurrent.CopyOnWriteArrayList<>();

        @Override
        public void broadcast(String json) {
            frames.add(json);
        }
    }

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
    void nestedTraceMergesIntoParentAsOneContinuousFlow() throws Exception {
        try (var outer = recorder.startTrace("outer")) {
            recorder.hit("step-a"); // outer:  outer -> step-a
            try (var inner = recorder.startTrace("inner")) { // a @Trace reached from inside "outer"
                recorder.hit("inner-1"); // inner:  inner -> inner-1
                recorder.hit("inner-2"); // inner:  inner-1 -> inner-2
            }
            recorder.hit("step-b"); // back in outer: continues from the module's last node (inner-2)
        }
        awaitType("close", 1); // close is the last frame — its arrival means all earlier frames are in

        // Linked: an edge from the parent's current node into the module entry.
        assertThat(registry.edge("step-a->inner")).isNotNull();
        // The module's own steps chain after its entry.
        assertThat(registry.edge("inner->inner-1")).isNotNull();
        assertThat(registry.edge("inner-1->inner-2")).isNotNull();
        // Flat/merge: after the module returns, the flow continues from its last node (inner-2),
        // not from where the caller was before the call — one continuous graph, no dangling branch.
        assertThat(registry.edge("inner-2->step-b")).isNotNull();
        assertThat(registry.edge("step-a->step-b")).isNull();

        // A @Trace node stays an entry, so the module boundary is still visible inline.
        assertThat(registry.node("inner").kind()).isEqualTo("entry");

        // Exactly one trace lifecycle: the outer root. The nested trace emits no open/close of its own.
        var opens = framesOfType("open");
        assertThat(opens).hasSize(1);
        assertThat(opens.get(0).get("entry").asText()).isEqualTo("outer");
        var closes = framesOfType("close");
        assertThat(closes).hasSize(1);
        assertThat(closes.get(0).get("to").asText()).isEqualTo("outer");
    }

    @Test
    void nestedHitsCarryTheParentTraceId() throws Exception {
        String outerTraceId;
        try (var outer = recorder.startTrace("outer")) {
            outerTraceId = TraceContext.current().traceId();
            recorder.hit("a");
            try (var inner = recorder.startTrace("inner")) {
                // The child context shares the parent's traceId for one continuous live pulse.
                assertThat(TraceContext.current().traceId()).isEqualTo(outerTraceId);
                recorder.hit("b");
            }
        }
        awaitType("close", 1);

        var pulses = framesOfType("pulse");
        assertThat(pulses).isNotEmpty();
        assertThat(pulses).allSatisfy(
                p -> assertThat(p.get("traceId").asText()).isEqualTo(outerTraceId));
    }

    @Test
    void flowContinuesFromTheModulesLastNodeAfterNestedClose() {
        try (var outer = recorder.startTrace("outer")) {
            var ctx = TraceContext.current();
            recorder.hit("a");
            assertThat(ctx.currentNodeId()).isEqualTo("a");

            try (var inner = recorder.startTrace("inner")) {
                // Flat/merge: the nested trace runs in the same context, not a separate child.
                assertThat(TraceContext.current()).isSameAs(ctx);
                recorder.hit("b");
                assertThat(ctx.currentNodeId()).isEqualTo("b");
            }

            // Same context, now advanced to the module's last node — the caller resumes from there.
            assertThat(TraceContext.current()).isSameAs(ctx);
            assertThat(ctx.currentNodeId()).isEqualTo("b");
            recorder.hit("c");
            assertThat(registry.edge("b->c")).isNotNull();
            assertThat(registry.edge("a->c")).isNull();
        }
        assertThat(TraceContext.current()).isNull();
    }
}
