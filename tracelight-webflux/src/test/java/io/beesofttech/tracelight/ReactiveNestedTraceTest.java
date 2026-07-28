package io.beesofttech.tracelight;

import static org.assertj.core.api.Assertions.assertThat;

import io.micrometer.context.ContextRegistry;
import java.lang.reflect.Method;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.Signature;
import org.aspectj.lang.reflect.MethodSignature;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import reactor.core.publisher.Hooks;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;
import reactor.test.StepVerifier;

/**
 * End-to-end reactive nesting: a parent {@code @Trace} {@code Mono} that, across a real scheduler
 * thread hop, {@code flatMap}s into a child {@code @Trace} {@code Mono}. Proves the parent context
 * propagates over the boundary (via the {@link TraceContextThreadLocalAccessor} +
 * {@code Hooks.enableAutomaticContextPropagation()} that the autoconfig wires) so the nested trace
 * links into the parent flow, exactly as on a single thread.
 */
class ReactiveNestedTraceTest {

    private final GraphRegistry registry = new GraphRegistry();
    private final CollectingSink sink = new CollectingSink();
    private final TracelightBroadcaster broadcaster = new TracelightBroadcaster(registry, 0, sink);
    private final DefaultTraceRecorder recorder = new DefaultTraceRecorder(registry, broadcaster);
    private final ReactiveTraceAspect aspect = new ReactiveTraceAspect(recorder);

    @BeforeAll
    static void enablePropagation() {
        // Mirror TracelightWebFluxAutoConfiguration: bridge the ThreadLocal to the Reactor Context
        // and restore it across operator thread hops. Both calls are global and idempotent.
        ContextRegistry.getInstance().registerThreadLocalAccessor(new TraceContextThreadLocalAccessor());
        Hooks.enableAutomaticContextPropagation();
    }

    @AfterEach
    void tearDown() {
        TraceContext.clear();
    }

    private static final class CollectingSink implements MessageSink {
        final java.util.List<String> frames = new java.util.concurrent.CopyOnWriteArrayList<>();

        @Override
        public void broadcast(String json) {
            frames.add(json);
        }
    }

    // Reflection targets for the mocked join points (only their return type is read).
    Mono<String> parentM() { return Mono.empty(); }
    Mono<String> childM() { return Mono.empty(); }

    private ProceedingJoinPoint jp(String methodName, Object proceedResult) throws Throwable {
        ProceedingJoinPoint pjp = Mockito.mock(ProceedingJoinPoint.class);
        MethodSignature sig = Mockito.mock(MethodSignature.class);
        Method m = getClass().getDeclaredMethod(methodName);
        Mockito.when(sig.getMethod()).thenReturn(m);
        Mockito.when(sig.getReturnType()).thenReturn((Class) Mono.class);
        Mockito.when(pjp.getSignature()).thenReturn((Signature) sig);
        Mockito.when(pjp.proceed()).thenReturn(proceedResult);
        return pjp;
    }

    private Trace trace(String value) {
        Trace t = Mockito.mock(Trace.class);
        Mockito.when(t.value()).thenReturn(value);
        return t;
    }

    @Test
    @SuppressWarnings("unchecked")
    void nestedReactiveTraceLinksAcrossAThreadHop() throws Throwable {
        // Child @Trace body: on subscription, record a step inside the module.
        Mono<String> childBody = Mono.fromCallable(() -> {
            recorder.hit("child-step");
            return "c";
        });

        // Parent @Trace body: record a step, hop to another thread, then invoke the child @Trace
        // through the aspect (so the child goes through startTrace -> startNested).
        Mono<String> parentBody = Mono.fromCallable(() -> {
                    recorder.hit("parent-step");
                    return "p";
                })
                .publishOn(Schedulers.parallel())
                .flatMap(v -> {
                    try {
                        return (Mono<String>) aspect.around(jp("childM", childBody), trace("child"));
                    } catch (Throwable t) {
                        throw new RuntimeException(t);
                    }
                });

        Object out = aspect.around(jp("parentM", parentBody), trace("parent"));
        StepVerifier.create((Mono<String>) out).expectNext("c").verifyComplete();

        // Parent flow.
        assertThat(registry.edge("parent->parent-step")).isNotNull();
        // Nested link established across the thread hop: parent's current node -> module entry.
        assertThat(registry.edge("parent-step->child")).isNotNull();
        // The module's own step chains under its entry.
        assertThat(registry.edge("child->child-step")).isNotNull();
        // A @Trace node stays an entry even when reached from a parent.
        assertThat(registry.node("child").kind()).isEqualTo("entry");
    }
}
