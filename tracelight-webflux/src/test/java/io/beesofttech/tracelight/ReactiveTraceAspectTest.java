package io.beesofttech.tracelight;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.Signature;
import org.aspectj.lang.reflect.MethodSignature;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

class ReactiveTraceAspectTest {

    /** Records the lifecycle: start/close of a manual trace plus hits, in order. */
    static final class RecordingRecorder implements TraceRecorder {
        final List<String> events = new ArrayList<>();
        @Override public void hit(String name) { events.add("hit:" + name); }
        @Override public void error(Throwable t) { events.add("error"); }
        @Override public TraceScope startTrace(String name) {
            events.add("start:" + name);
            return new TraceScope(() -> events.add("close:" + name));
        }
    }

    Mono<String> monoMethod() { return Mono.just("ok"); }
    Flux<String> fluxMethod() { return Flux.just("a", "b"); }
    void syncMethod() { }

    private ProceedingJoinPoint jp(String methodName, Class<?> returnType, Object proceedResult) throws Throwable {
        ProceedingJoinPoint pjp = Mockito.mock(ProceedingJoinPoint.class);
        MethodSignature sig = Mockito.mock(MethodSignature.class);
        Method m = getClass().getDeclaredMethod(methodName);
        Mockito.when(sig.getMethod()).thenReturn(m);
        Mockito.when(sig.getReturnType()).thenReturn((Class) returnType);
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
    void monoOpensOnSubscribeAndClosesOnTerminal() throws Throwable {
        RecordingRecorder rec = new RecordingRecorder();
        var aspect = new ReactiveTraceAspect(rec);

        Object out = aspect.around(jp("monoMethod", Mono.class, Mono.just("ok")), trace("nightly"));

        assertThat(rec.events).isEmpty(); // deferred — nothing until subscription
        StepVerifier.create((Mono<String>) out).expectNext("ok").verifyComplete();
        assertThat(rec.events).containsExactly("start:nightly", "close:nightly");
    }

    @Test
    void monoClosesOnErrorSignal() throws Throwable {
        RecordingRecorder rec = new RecordingRecorder();
        var aspect = new ReactiveTraceAspect(rec);
        RuntimeException boom = new RuntimeException("boom");

        Object out = aspect.around(jp("monoMethod", Mono.class, Mono.error(boom)), trace("job"));

        StepVerifier.create((Mono<?>) out).expectErrorMatches(t -> t == boom).verify();
        assertThat(rec.events).containsExactly("start:job", "close:job");
    }

    @Test
    void fluxOpensOnSubscribeAndClosesOnTerminal() throws Throwable {
        RecordingRecorder rec = new RecordingRecorder();
        var aspect = new ReactiveTraceAspect(rec);

        Object out = aspect.around(jp("fluxMethod", Flux.class, Flux.just("a", "b")), trace("stream"));

        assertThat(rec.events).isEmpty();
        StepVerifier.create((Flux<String>) out).expectNext("a", "b").verifyComplete();
        assertThat(rec.events).containsExactly("start:stream", "close:stream");
    }

    @Test
    void syncVoidMethodOpensAndClosesAroundTheCall() throws Throwable {
        RecordingRecorder rec = new RecordingRecorder();
        var aspect = new ReactiveTraceAspect(rec);

        aspect.around(jp("syncMethod", void.class, null), trace("cleanup"));

        assertThat(rec.events).containsExactly("start:cleanup", "close:cleanup");
    }

    @Test
    void emptyAnnotationValueFallsBackToFullyQualifiedName() throws Throwable {
        RecordingRecorder rec = new RecordingRecorder();
        var aspect = new ReactiveTraceAspect(rec);
        String fqn = getClass().getName() + ".monoMethod";

        Object out = aspect.around(jp("monoMethod", Mono.class, Mono.just("ok")), trace(""));
        StepVerifier.create((Mono<String>) out).expectNext("ok").verifyComplete();
        assertThat(rec.events).containsExactly("start:" + fqn, "close:" + fqn);
    }
}
