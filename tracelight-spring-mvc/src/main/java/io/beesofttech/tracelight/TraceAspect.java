package io.beesofttech.tracelight;

import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;

/**
 * Turns a {@link Trace}-annotated method into a manual {@link Tracelight#trace(String)} scope around
 * the whole method call: the trace opens before the method body and closes when it returns or throws.
 */
@Aspect
public class TraceAspect {

    private final TraceRecorder recorder;

    public TraceAspect(TraceRecorder recorder) {
        this.recorder = recorder;
    }

    @Around("@annotation(trace)")
    public Object around(ProceedingJoinPoint joinPoint, Trace trace) throws Throwable {
        try (TraceScope scope = recorder.startTrace(trace.value())) {
            return joinPoint.proceed();
        }
    }
}
