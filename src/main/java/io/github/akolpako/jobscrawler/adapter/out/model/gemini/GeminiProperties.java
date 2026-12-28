package io.github.akolpako.jobscrawler.adapter.out.model.gemini;

import java.net.URI;
import java.time.Duration;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * How the server reaches Google Gemini. The address is fixed: the property exists for tests and is never set from the UI,
 * so that the key goes nowhere else.
 *
 * @param url            {@code https://generativelanguage.googleapis.com} unless set
 * @param connectTimeout 10 seconds unless set
 * @param readTimeout    5 minutes unless set: an answer of the rating takes far longer than a page of a site
 * @param quickTimeout   10 seconds unless set: how long someone at a form waits for the list of models
 */
@ConfigurationProperties("jobs.model.gemini")
record GeminiProperties(
        @Nullable URI url,
        @Nullable Duration connectTimeout,
        @Nullable Duration readTimeout,
        @Nullable Duration quickTimeout) {

    static final URI API = URI.create("https://generativelanguage.googleapis.com");
    static final Duration QUICK = Duration.ofSeconds(10);

    URI address() {
        return url == null ? API : url;
    }

    Duration connect() {
        return connectTimeout == null ? Duration.ofSeconds(10) : connectTimeout;
    }

    Duration read() {
        return readTimeout == null ? Duration.ofMinutes(5) : readTimeout;
    }

    Duration quick() {
        return quickTimeout == null ? QUICK : quickTimeout;
    }
}
