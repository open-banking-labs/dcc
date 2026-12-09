package cn.org.openbanking.dcc;

import org.junit.jupiter.api.Test;
import org.springframework.http.server.PathContainer;
import org.springframework.web.util.pattern.PathPatternParser;

import static org.assertj.core.api.Assertions.assertThat;

class SpaWebConfigurationTest {

    private final PathPatternParser parser = new PathPatternParser();

    @Test
    void matchesSpaRoutesButNotReservedPrefixesOrAssetPaths() {
        assertThat(matches("/")).isTrue();
        assertThat(matches("/search")).isTrue();
        assertThat(matches("/concepts/c-1")).isTrue();
        assertThat(matches("/apix")).isTrue();

        assertThat(matches("/api")).isFalse();
        assertThat(matches("/api/v1/search")).isFalse();
        assertThat(matches("/mcp")).isFalse();
        assertThat(matches("/mcp/tools")).isFalse();
        assertThat(matches("/actuator")).isFalse();
        assertThat(matches("/actuator/health")).isFalse();
        assertThat(matches("/assets/index-DKZ09M5s.js")).isFalse();
        assertThat(matches("/favicon.ico")).isFalse();
        assertThat(matches("/foo/bar.js")).isFalse();
    }

    private boolean matches(String path) {
        PathContainer request = PathContainer.parsePath(path);
        return SpaWebConfiguration.ROUTE_PATTERNS.stream()
                .anyMatch(pattern -> parser.parse(pattern).matches(request));
    }
}
