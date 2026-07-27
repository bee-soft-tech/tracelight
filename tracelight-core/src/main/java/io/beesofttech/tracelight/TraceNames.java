package io.beesofttech.tracelight;

import java.lang.reflect.Method;

/**
 * Builds the default graph-node name for a {@link TracePoint}/{@link Trace}-annotated method when no
 * explicit name is given. Uses the <b>fully-qualified</b> {@code declaringClass.methodName} (e.g.
 * {@code com.acme.jobs.ReportJob.run}) so two methods that share a simple name in different classes
 * stay distinct nodes instead of merging. Pass an explicit annotation value to override it.
 */
public final class TraceNames {

    private TraceNames() {
    }

    /** Fully-qualified {@code declaringClass.methodName} for the given method. */
    public static String qualified(Method method) {
        return method.getDeclaringClass().getName() + "." + method.getName();
    }
}
