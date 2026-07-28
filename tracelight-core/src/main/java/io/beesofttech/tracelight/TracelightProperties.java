package io.beesofttech.tracelight;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Configuration under the {@code tracelight.*} prefix. */
@ConfigurationProperties(prefix = "tracelight")
public class TracelightProperties {

    /**
     * Master switch — <b>opt-in</b>. Tracelight is <b>disabled by default</b>: adding the library
     * does nothing until you set {@code tracelight.enabled=true}. While disabled, no auto-configuration
     * runs — no WebSocket endpoint, no aspects, no broadcaster — so there is zero overhead and no
     * WebSocket traffic, and {@code @Trace}/{@code @TracePoint}/{@code Tracelight.hit(...)} are inert
     * no-ops.
     */
    private boolean enabled = false;

    /** Base path for Tracelight endpoints. The WebSocket lives at {@code basePath + "/ws"}. */
    private String basePath = "/tracelight";

    /**
     * How often (ms) to flush hit events to clients.
     *
     * <p>{@code 0} (the default) sends one {@code pulse} event per hit, each carrying the request's
     * {@code traceId} plus {@code open}/{@code close} frames. This is what the per-request features
     * need: single-request animation, and <b>recording &amp; slow-motion replay</b>.
     *
     * <p>A positive value coalesces hits over the window into a single aggregated {@code batch} event
     * — flat WebSocket volume under very heavy traffic, but there is <b>no per-request identity</b> in
     * a batch, so per-request animation and recording/replay do not work in this mode. Use it only
     * when the traffic volume actually requires it.
     */
    private long flushIntervalMs = 0;

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public String getBasePath() {
        return basePath;
    }

    public void setBasePath(String basePath) {
        this.basePath = basePath;
    }

    public long getFlushIntervalMs() {
        return flushIntervalMs;
    }

    public void setFlushIntervalMs(long flushIntervalMs) {
        this.flushIntervalMs = flushIntervalMs;
    }
}
