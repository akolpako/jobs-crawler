package io.github.akolpako.jobscrawler.domain.fixture;

import io.github.akolpako.jobscrawler.domain.run.NextAttempt;
import io.github.akolpako.jobscrawler.domain.run.RequestEndpoint;
import io.github.akolpako.jobscrawler.domain.run.RequestSearch;
import io.github.akolpako.jobscrawler.domain.run.WaitReason;
import java.time.Duration;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * The attempt a running collect run waits for, by default the third one of the second page of the search "java" in
 * Zurich, at 08:02 on 14 November 2026 after a pause of two minutes for the site's check.
 */
public final class NextAttemptFixture {

    private WaitReason reason = WaitReason.THROTTLED;
    private Instant at = Instant.parse("2026-11-14T08:02:00Z");
    private @Nullable Duration pause = Duration.ofMinutes(2);
    private RequestEndpoint endpoint = RequestEndpoint.SEARCH;
    private String target = "page=2";
    private @Nullable RequestSearch search = new RequestSearch("java", "Zurich", 2);
    private int attempt = 3;

    private NextAttemptFixture() {}

    public static NextAttemptFixture create() {
        return new NextAttemptFixture();
    }

    public NextAttemptFixture withReason(WaitReason reason) {
        this.reason = reason;
        return this;
    }

    public NextAttemptFixture at(Instant at) {
        this.at = at;
        return this;
    }

    public NextAttemptFixture withPause(Duration pause) {
        this.pause = pause;
        return this;
    }

    /** As stored before the length of the pause was recorded. */
    public NextAttemptFixture withoutPause() {
        this.pause = null;
        return this;
    }

    /** The page {@code page} of the search for {@code keywords} in {@code location}. */
    public NextAttemptFixture ofSearch(String keywords, @Nullable String location, int page) {
        this.endpoint = RequestEndpoint.SEARCH;
        this.target = "page=" + page;
        this.search = new RequestSearch(keywords, location, page);
        return this;
    }

    /** The page of the posting {@code externalId}. */
    public NextAttemptFixture ofPosting(String externalId) {
        this.endpoint = RequestEndpoint.POSTING;
        this.target = externalId;
        this.search = null;
        return this;
    }

    public NextAttemptFixture withAttempt(int attempt) {
        this.attempt = attempt;
        return this;
    }

    public NextAttempt build() {
        return new NextAttempt(reason, at, pause, endpoint, target, search, attempt);
    }
}
