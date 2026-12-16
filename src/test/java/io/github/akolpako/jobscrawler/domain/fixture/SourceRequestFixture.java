package io.github.akolpako.jobscrawler.domain.fixture;

import io.github.akolpako.jobscrawler.domain.run.RequestEndpoint;
import io.github.akolpako.jobscrawler.domain.run.RequestOutcome;
import io.github.akolpako.jobscrawler.domain.run.RequestSearch;
import io.github.akolpako.jobscrawler.domain.run.SourceRequest;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * One attempt of a run's journal, by default the first attempt of the first search page, refused with the site's
 * check (429) after 900 ms at 08:00 on 14 November 2026, with {@code x-li-fabric} {@code prod-lor1}, {@code x-li-pop}
 * {@code pop-ezh1}, no {@code Retry-After} and the cookie {@code ccookie} set; neither the search nor the cards found
 * are recorded.
 */
public final class SourceRequestFixture {

    private int n = 1;
    private RequestEndpoint endpoint = RequestEndpoint.SEARCH;
    private String target = "start=0";
    private int attempt = 1;
    private Instant sentAt = Instant.parse("2026-11-14T08:00:00Z");
    private long ms = 900;
    private @Nullable Integer status = 429;
    private RequestOutcome outcome = RequestOutcome.THROTTLED;
    private @Nullable String fabric = "prod-lor1";
    private @Nullable String pop = "pop-ezh1";
    private @Nullable String retryAfter;
    private List<String> setCookieNames = List.of("ccookie");
    private @Nullable RequestSearch search;
    private @Nullable Integer found;

    private SourceRequestFixture() {}

    public static SourceRequestFixture create() {
        return new SourceRequestFixture();
    }

    public SourceRequestFixture withN(int n) {
        this.n = n;
        return this;
    }

    /** The page of the posting {@code externalId}. */
    public SourceRequestFixture ofPosting(String externalId) {
        this.endpoint = RequestEndpoint.POSTING;
        this.target = externalId;
        return this;
    }

    /** The page {@code page} of the search for {@code keywords} in {@code location}. */
    public SourceRequestFixture ofSearch(String keywords, @Nullable String location, int page) {
        this.endpoint = RequestEndpoint.SEARCH;
        this.target = "page=" + page;
        this.search = new RequestSearch(keywords, location, page);
        return this;
    }

    /** Answered with a page of {@code found} cards. */
    public SourceRequestFixture withFound(int found) {
        this.found = found;
        return answered(200, RequestOutcome.OK);
    }

    public SourceRequestFixture withAttempt(int attempt) {
        this.attempt = attempt;
        return this;
    }

    public SourceRequestFixture sentAt(Instant sentAt, long ms) {
        this.sentAt = sentAt;
        this.ms = ms;
        return this;
    }

    /** @param status {@code null} when no answer came */
    public SourceRequestFixture answered(@Nullable Integer status, RequestOutcome outcome) {
        this.status = status;
        this.outcome = outcome;
        return this;
    }

    /** The site's headers; {@code null} for one the answer did not have. */
    public SourceRequestFixture withHeaders(
            @Nullable String fabric, @Nullable String pop, @Nullable String retryAfter) {
        this.fabric = fabric;
        this.pop = pop;
        this.retryAfter = retryAfter;
        return this;
    }

    public SourceRequestFixture withSetCookieNames(String... names) {
        this.setCookieNames = List.of(names);
        return this;
    }

    public SourceRequest build() {
        return new SourceRequest(
                n,
                endpoint,
                target,
                attempt,
                sentAt,
                ms,
                status,
                outcome,
                fabric,
                pop,
                retryAfter,
                setCookieNames,
                search,
                found);
    }
}
