package io.beesofttech.tracelight;

import org.springframework.util.AntPathMatcher;

import java.util.List;

/**
 * Decides which request paths are traced, from {@code tracelight.include} / {@code tracelight.exclude}
 * Ant-style patterns (e.g. {@code /api/**}).
 *
 * <p>The default is <b>exclude-everything</b>: with no {@code include} patterns nothing is traced, so
 * an app with many endpoints stays quiet until it opts specific routes in. A path is traced when it
 * matches at least one {@code include} pattern <b>and</b> no {@code exclude} pattern — exclude always
 * wins.
 */
public final class PathFilter {

    private final AntPathMatcher matcher = new AntPathMatcher();
    private final List<String> include;
    private final List<String> exclude;

    public PathFilter(List<String> include, List<String> exclude) {
        this.include = include == null ? List.of() : include;
        this.exclude = exclude == null ? List.of() : exclude;
    }

    /** True if {@code path} should be traced under the configured include/exclude patterns. */
    public boolean shouldTrace(String path) {
        if (path == null) {
            return false;
        }
        if (!matchesAny(include, path)) {
            return false;
        }
        return !matchesAny(exclude, path);
    }

    private boolean matchesAny(List<String> patterns, String path) {
        for (String pattern : patterns) {
            if (matcher.match(pattern, path)) {
                return true;
            }
        }
        return false;
    }
}
