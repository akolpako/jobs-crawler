package io.github.akolpako.jobscrawler;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.adapter.out.source.linkedin.CurlImpersonateBinary;
import io.github.akolpako.jobscrawler.adapter.out.source.linkedin.CurlImpersonateProperties;
import io.github.akolpako.jobscrawler.adapter.out.source.linkedin.LinkedInSource;
import io.github.akolpako.jobscrawler.application.port.out.collect.SourceUnavailableException;
import io.github.akolpako.jobscrawler.domain.config.SearchQuery;
import java.net.ProxySelector;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.http.client.HttpClientSettings;
import org.springframework.web.client.RestClient;

class LinkedInSourceOnTheStandTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-02T08:00:00Z"), ZoneOffset.UTC);
    private static final CurlImpersonateProperties REAL_BINARY =
            new CurlImpersonateProperties(CurlImpersonateBinary.path().toString(), "chrome152_macos", null);

    private final ProxySelector originalSelector = ProxySelector.getDefault();

    @BeforeEach
    void closeTheWayOut() {
        ProxySelector.setDefault(new LoopbackOnlyProxySelector(E2eServer.DEAD_END));
    }

    @AfterEach
    void restoreProxySelector() {
        ProxySelector.setDefault(originalSelector);
    }

    @Test
    void search_curlProcess_endsAtTheDeadEndOfTheLoopback() {
        LinkedInSource source = new LinkedInSource(
                RestClient.builder(),
                HttpClientSettings.defaults().withTimeouts(Duration.ofSeconds(2), Duration.ofSeconds(2)),
                REAL_BINARY,
                CLOCK);

        assertThatThrownBy(() -> source.search(new SearchQuery("java", "Switzerland"), Duration.ofDays(1), 0))
                .isInstanceOf(SourceUnavailableException.class)
                .hasMessageContaining("exited with 7")
                .hasMessageContaining("over proxy localhost");
    }
}
