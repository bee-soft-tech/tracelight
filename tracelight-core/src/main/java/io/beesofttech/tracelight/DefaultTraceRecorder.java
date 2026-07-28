package io.beesofttech.tracelight;

/**
 * Default recorder: reads the {@link TraceContext}, records the hit in the
 * {@link GraphRegistry}, advances the context's current node, and pushes the
 * resulting events through the {@link TracelightBroadcaster}.
 */
public class DefaultTraceRecorder implements TraceRecorder {

    private final GraphRegistry registry;
    private final TracelightBroadcaster broadcaster;

    public DefaultTraceRecorder(GraphRegistry registry, TracelightBroadcaster broadcaster) {
        this.registry = registry;
        this.broadcaster = broadcaster;
    }

    @Override
    public TraceScope startTrace(String name) {
        if (name == null || name.isEmpty()) {
            return TraceScope.NOOP;
        }
        // A @Trace reached from inside another trace (e.g. an entrypoint baked into a shipped JAR)
        // links into that flow instead of starting a separate, disconnected root.
        var parent = TraceContext.current();
        return (parent == null) ? startRoot(name) : startNested(name, parent);
    }

    /** Opens a fresh trace rooted at {@code name} — the entry point of a request or manual scope. */
    private TraceScope startRoot(String name) {
        var created = registry.ensureEntry(name, name);
        if (created != null) {
            broadcaster.onTopologyNode(created);
        }
        broadcaster.onEntryHit(name, registry.recordEntryHit(name));

        var ctx = TraceContext.start(name);
        broadcaster.onTraceOpen(ctx.traceId(), name);

        return new TraceScope(() -> {
            broadcaster.onTraceComplete(ctx.traceId(), ctx.currentNodeId(), name, ctx.lastHitNanos());
            TraceContext.set(null); // root: no enclosing context to restore
        });
    }

    /**
     * Merges a nested trace into its {@code parent} as one continuous flow: an edge from the parent's
     * current node into the module's entry, then the parent is advanced through the module so its own
     * steps chain in the same context and — on return — the caller resumes from the module's last node
     * (not from where it was before the call). This keeps the whole path one connected graph and
     * honours Tracelight's core "previous hit -> current hit = edge" invariant. The module's entry
     * stays an {@code entry} node so its boundary is still visible inline. Emits no open/close of its
     * own: this is part of the parent trace, not a new one, and its close is a no-op — the parent
     * context simply continues.
     */
    private TraceScope startNested(String name, TraceContext parent) {
        long now = System.nanoTime();
        long elapsed = now - parent.lastHitNanos();
        String from = parent.currentNodeId();

        var created = registry.ensureEntry(name, name); // module boundary stays an entry node, inline
        if (created != null) {
            broadcaster.onTopologyNode(created);
        }
        broadcaster.onHit(registry.recordHit(name, from, elapsed), parent.traceId());

        parent.currentNodeId(name);
        parent.lastHitNanos(now);

        return TraceScope.NOOP; // nothing to restore — the flow continues from the module's last node
    }

    @Override
    public void hit(String name) {
        if (name == null || name.isEmpty()) {
            return;
        }
        var ctx = TraceContext.current();
        var from = (ctx != null) ? ctx.currentNodeId() : null;
        var traceId = (ctx != null) ? ctx.traceId() : "-";

        long now = System.nanoTime();
        long elapsedNanos = (ctx != null) ? now - ctx.lastHitNanos() : -1;

        var result = registry.recordHit(name, from, elapsedNanos);

        if (ctx != null) {
            ctx.currentNodeId(name);
            ctx.lastHitNanos(now);
        }
        broadcaster.onHit(result, traceId);
    }

    /** Number of stack frames captured per error node. */
    private static final int MAX_FRAMES = 10;

    @Override
    public void error(Throwable t) {
        if (t == null) {
            return;
        }
        var ctx = TraceContext.current();
        // Dedup: the same throwable unwinding through nested @TracePoint methods is recorded once.
        if (ctx != null && !ctx.markErrorIfNew(t)) {
            return;
        }
        var from = (ctx != null) ? ctx.currentNodeId() : GraphRegistry.ENTRY_ID;
        var traceId = (ctx != null) ? ctx.traceId() : "-";

        var simpleName = t.getClass().getSimpleName();
        var stack = new java.util.ArrayList<String>(MAX_FRAMES);
        var frames = t.getStackTrace();
        for (int i = 0; i < frames.length && i < MAX_FRAMES; i++) {
            stack.add(frames[i].toString());
        }

        var result = registry.recordError(from, simpleName, t.getMessage(), stack);
        // An error is a leaf — leave currentNodeId untouched so the request can keep unwinding.
        broadcaster.onHit(result, traceId);
    }
}
