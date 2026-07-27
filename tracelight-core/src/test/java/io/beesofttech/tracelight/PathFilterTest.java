package io.beesofttech.tracelight;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class PathFilterTest {

    @Test
    void tracesNothingWhenNoIncludePatternsAreConfigured() {
        var filter = new PathFilter(List.of(), List.of());
        assertThat(filter.shouldTrace("/api/orders")).isFalse();
        assertThat(filter.shouldTrace("/")).isFalse();
        assertThat(filter.shouldTrace("/anything/at/all")).isFalse();
    }

    @Test
    void includeWildcardTracesEverything() {
        var filter = new PathFilter(List.of("/**"), List.of());
        assertThat(filter.shouldTrace("/api/orders")).isTrue();
        assertThat(filter.shouldTrace("/")).isTrue();
        assertThat(filter.shouldTrace("/x/y/z")).isTrue();
    }

    @Test
    void onlyIncludedPathsAreTraced() {
        var filter = new PathFilter(List.of("/api/**"), List.of());
        assertThat(filter.shouldTrace("/api/orders")).isTrue();
        assertThat(filter.shouldTrace("/api/users/42")).isTrue();
        assertThat(filter.shouldTrace("/public/home")).isFalse();
    }

    @Test
    void excludeSubtractsFromInclude() {
        var filter = new PathFilter(List.of("/api/**"), List.of("/api/health", "/api/**/internal"));
        assertThat(filter.shouldTrace("/api/orders")).isTrue();
        assertThat(filter.shouldTrace("/api/health")).isFalse();
        assertThat(filter.shouldTrace("/api/v1/internal")).isFalse();
    }

    @Test
    void excludeWinsWhenAPathMatchesBoth() {
        var filter = new PathFilter(List.of("/**"), List.of("/actuator/**"));
        assertThat(filter.shouldTrace("/api/orders")).isTrue();
        assertThat(filter.shouldTrace("/actuator/health")).isFalse();
    }

    @Test
    void nullPathIsNotTraced() {
        var filter = new PathFilter(List.of("/**"), List.of());
        assertThat(filter.shouldTrace(null)).isFalse();
    }
}
