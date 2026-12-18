package io.github.akolpako.jobscrawler.adapter.out.source.linkedin;

import io.github.akolpako.jobscrawler.application.port.out.collect.AnswerLog;
import io.github.akolpako.jobscrawler.application.port.out.collect.PostingText;
import io.github.akolpako.jobscrawler.application.port.out.collect.SearchPage;
import io.github.akolpako.jobscrawler.application.port.out.collect.SourceBadge;
import io.github.akolpako.jobscrawler.application.port.out.collect.VacancySource;
import io.github.akolpako.jobscrawler.domain.config.SearchQuery;
import io.github.akolpako.jobscrawler.domain.config.SourceConfig;
import io.github.akolpako.jobscrawler.domain.config.SourceLimits;
import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.http.client.HttpClientSettings;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * LinkedIn through its guest pages, without an account: the search fragment of ten cards a page and the fragment of
 * one posting. Search is limited to full-time postings published within the period and asks for the newest first. A
 * posting counts as taken down only on the banner of its top card without an apply button; whatever else the fragment
 * shows is unknown, and the vacancy stays as it is.
 */
@Component
@EnableConfigurationProperties(CurlImpersonateProperties.class)
public class LinkedInSource implements VacancySource {

    static final String ID = "linkedin";
    static final String BASE_URL = "https://www.linkedin.com";

    private static final SourceBadge BADGE = new SourceBadge("LinkedIn", "L", "#0a66c2");
    private static final URI TERMS = URI.create("https://www.linkedin.com/legal/user-agreement");
    /**
     * Off and without keywords. The guest search blocks fast, so the start is small and the user raises it: eight to
     * twelve seconds between requests, six hours between runs, 80 requests a day, three pages of ten cards a search
     * and ten texts a run.
     */
    private static final SourceConfig DEFAULT_CONFIG =
            SourceConfig.unsaved(ID, false, List.of(), List.of(), new SourceLimits(3, 10, 8000, 360, 80));

    private final RestClient client;
    private final Clock clock;

    /**
     * Sends through curl-impersonate, so that TLS and HTTP/2 are those of Chrome; the other sources keep the shared
     * client.
     */
    @Autowired
    public LinkedInSource(
            RestClient.Builder builder, HttpClientSettings settings, CurlImpersonateProperties curl, Clock clock) {
        this(builder.requestFactory(new CurlImpersonateRequestFactory(curl, settings)), clock);
    }

    /** With the request factory the builder already has. */
    LinkedInSource(RestClient.Builder builder, Clock clock) {
        this.clock = clock;
        this.client = builder.baseUrl(BASE_URL).build();
    }

    /** The address of a posting for a person. */
    static String viewUrl(String number) {
        return BASE_URL + "/jobs/view/" + number + "/";
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public Set<String> countries() {
        return Set.of();
    }

    @Override
    public SourceBadge badge() {
        return BADGE;
    }

    @Override
    public Optional<URI> termsUrl() {
        return Optional.of(TERMS);
    }

    @Override
    public SourceConfig defaultConfig() {
        return DEFAULT_CONFIG;
    }

    /** A session of the requests of one run, sharing the cookies the site sets for the guest. */
    @Override
    public VacancySource session(AnswerLog answers) {
        return new LinkedInSession(this, client, clock, answers);
    }

    /** One request outside a run: a session of its own, without cookies. */
    @Override
    public SearchPage search(SearchQuery query, Duration period, int page) {
        return session(AnswerLog.NONE).search(query, period, page);
    }

    @Override
    public PostingText fetchText(String externalId) {
        return session(AnswerLog.NONE).fetchText(externalId);
    }

    @Override
    public boolean isOpen(String externalId) {
        return session(AnswerLog.NONE).isOpen(externalId);
    }
}
