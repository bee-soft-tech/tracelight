package io.beesofttech.tracelight;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class TracelightPropertiesTest {

    @Test
    void defaultsEnableTheFullPerRequestFeatureSet() {
        var props = new TracelightProperties();

        assertThat(props.isEnabled()).isTrue();
        assertThat(props.getBasePath()).isEqualTo("/tracelight");
        // Immediate mode by default: one pulse per hit, so single-request animation and
        // recording/replay work out of the box. Batched mode (> 0) is an explicit opt-in that
        // trades those per-request features for flat WebSocket volume under heavy traffic.
        assertThat(props.getFlushIntervalMs()).isZero();
    }
}
