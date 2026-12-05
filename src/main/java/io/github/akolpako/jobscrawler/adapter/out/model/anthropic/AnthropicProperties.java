package io.github.akolpako.jobscrawler.adapter.out.model.anthropic;

import java.net.URI;
import java.time.Duration;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * How the server reaches Anthropic. The address is fixed: the property exists for tests and is never set from the
 * UI, so that the key goes nowhere else.
 *
 * @param url            {@code https://api.anthropic.com} unless set
 * @param connectTimeout 10 seconds unless set
 * @param readTimeout    5 minutes unless set: an answer of the rating takes far longer than a page of a site
 */
@ConfigurationProperties("jobs.model.anthropic")
record AnthropicProperties(
        @Nullable URI url,
        @Nullable Duration connectTimeout,
        @Nullable Duration readTimeout) {

    static final URI API = URI.create("https://api.anthropic.com");

    URI address() {
        return url == null ? API : url;
    }

    Duration connect() {
        return connectTimeout == null ? Duration.ofSeconds(10) : connectTimeout;
    }

    Duration read() {
        return readTimeout == null ? Duration.ofMinutes(5) : readTimeout;
    }
}
