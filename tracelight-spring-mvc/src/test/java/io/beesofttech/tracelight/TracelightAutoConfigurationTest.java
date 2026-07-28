package io.beesofttech.tracelight;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;

class TracelightAutoConfigurationTest {

    private final WebApplicationContextRunner runner = new WebApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(
                    TracelightCoreAutoConfiguration.class,
                    TracelightAutoConfiguration.class));

    @Test
    void servletContextWiresTheEngineWhenEnabled() {
        runner.withPropertyValues("tracelight.enabled=true").run(context -> {
            assertThat(context).hasSingleBean(GraphRegistry.class);
            assertThat(context).hasSingleBean(ServletMessageSink.class);
            assertThat(context).hasSingleBean(TracelightBroadcaster.class);
            assertThat(context).hasSingleBean(TraceRecorder.class);
            assertThat(context).hasSingleBean(TracePointAspect.class);
            assertThat(context).hasSingleBean(TraceAspect.class);
            assertThat(context).hasSingleBean(TracelightController.class);
        });
    }

    @Test
    void absentPropertyDoesNotActivate() {
        // Opt-in: with no tracelight.enabled set, nothing wires — no engine, no WebSocket, no traffic.
        runner.run(context -> {
            assertThat(context).doesNotHaveBean(ServletMessageSink.class);
            assertThat(context).doesNotHaveBean(TracelightBroadcaster.class);
            assertThat(context).doesNotHaveBean(GraphRegistry.class);
        });
    }

    @Test
    void disabledPropertyDeactivates() {
        runner.withPropertyValues("tracelight.enabled=false")
                .run(context -> assertThat(context).doesNotHaveBean(ServletMessageSink.class));
    }
}
