package io.beesofttech.tracelight;

import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Reactive counterpart of the servlet {@code TraceAspect}. For a {@link Trace}-annotated method that
 * returns a {@link Mono}/{@link Flux}, the trace must span the subscription (real execution), so the
 * scope is opened on subscribe and closed on the terminal signal, with the {@link TraceContext}
 * carried through the Reactor Context so downstream {@link Tracelight#hit(String)} calls attach to it.
 * Non-reactive methods (e.g. a {@code void} {@code @Scheduled} job) keep synchronous semantics.
 */
@Aspect
public class ReactiveTraceAspect {

    private final TraceRecorder recorder;

    public ReactiveTraceAspect(TraceRecorder recorder) {
        this.recorder = recorder;
    }

    @Around("@annotation(trace)")
    public Object around(ProceedingJoinPoint joinPoint, Trace trace) throws Throwable {
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        String name = trace.value();
        if (name == null || name.isEmpty()) {
            name = TraceNames.qualified(signature.getMethod());
        }
        final String traceName = name;
        Class<?> returnType = signature.getReturnType();

        if (Mono.class.isAssignableFrom(returnType)) {
            return Mono.defer(() -> (Mono<?>) openThenProceed(joinPoint, traceName, true));
        }
        if (Flux.class.isAssignableFrom(returnType)) {
            return Flux.defer(() -> (Flux<?>) openThenProceed(joinPoint, traceName, false));
        }

        // Synchronous method (e.g. a void @Scheduled job): open a scope around the blocking call.
        try (TraceScope scope = recorder.startTrace(traceName)) {
            return joinPoint.proceed();
        }
    }

    /**
     * Runs at subscription time (inside {@code defer}): opens the scope, moves the fresh context off
     * the ThreadLocal into the Reactor Context, assembles the method's publisher, and closes the
     * scope on the terminal signal.
     */
    private Object openThenProceed(ProceedingJoinPoint joinPoint, String traceName, boolean mono) {
        TraceScope scope = recorder.startTrace(traceName);
        TraceContext ctx = TraceContext.current();
        TraceContext.set(null); // carry via the Reactor Context, don't leak onto the subscribing thread
        try {
            if (mono) {
                Mono<?> inner = ((Mono<?>) joinPoint.proceed()).doFinally(sig -> scope.close());
                return ctx == null ? inner
                        : inner.contextWrite(c -> c.put(TraceContextThreadLocalAccessor.KEY, ctx));
            }
            Flux<?> inner = ((Flux<?>) joinPoint.proceed()).doFinally(sig -> scope.close());
            return ctx == null ? inner
                    : inner.contextWrite(c -> c.put(TraceContextThreadLocalAccessor.KEY, ctx));
        } catch (Throwable t) {
            scope.close();
            return mono ? Mono.error(t) : Flux.error(t);
        }
    }
}
