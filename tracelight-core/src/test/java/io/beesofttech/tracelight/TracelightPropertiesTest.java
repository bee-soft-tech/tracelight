package io.beesofttech.tracelight;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class TracelightPropertiesTest {

    @Test
    void defaultsAreOptInWithImmediateStreaming() {
        var props = new TracelightProperties();

        // Opt-in: Tracelight is disabled by default — nothing runs until tracelight.enabled=true.
        assertThat(props.isEnabled()).isFalse();
        assertThat(props.getBasePath()).isEqualTo("/tracelight");
        // Immediate mode by default: one pulse per hit, so single-request animation and
        // recording/replay work out of the box. Batched mode (> 0) is an explicit opt-in that
        // trades those per-request features for flat WebSocket volume under heavy traffic.
        assertThat(props.getFlushIntervalMs()).isZero();
    }
}
