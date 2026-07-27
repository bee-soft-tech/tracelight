package io.beesofttech.tracelight;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.List;

/** Configuration under the {@code tracelight.*} prefix. */
@ConfigurationProperties(prefix = "tracelight")
public class TracelightProperties {

    /** Master switch. Set {@code tracelight.enabled=false} to disable entirely. */
    private boolean enabled = true;

    /**
     * Ant-style path patterns (e.g. {@code /api/**}) whose HTTP requests are traced. The default is
     * <b>empty, meaning nothing is traced</b> — opt routes in explicitly so an app with many
     * endpoints stays quiet until you choose what to monitor. A request is traced when its path
     * matches at least one {@code include} pattern and no {@link #exclude} pattern.
     */
    private List<String> include = new ArrayList<>();

    /**
     * Ant-style path patterns subtracted from {@link #include} (e.g. {@code /api/**&#47;health}).
     * Exclude always wins over include.
     */
    private List<String> exclude = new ArrayList<>();

    /** Base path for Tracelight endpoints. The WebSocket lives at {@code basePath + "/ws"}. */
    private String basePath = "/tracelight";

    /**
     * How often (ms) to flush aggregated hit events to clients. With a positive value,
     * hits are coalesced over the window and sent as one {@code batch} event — essential
     * under heavy traffic. Set to {@code 0} to send one {@code pulse} event per hit.
     */
    private long flushIntervalMs = 100;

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

    public List<String> getInclude() {
        return include;
    }

    public void setInclude(List<String> include) {
        this.include = include;
    }

    public List<String> getExclude() {
        return exclude;
    }

    public void setExclude(List<String> exclude) {
        this.exclude = exclude;
    }
}
