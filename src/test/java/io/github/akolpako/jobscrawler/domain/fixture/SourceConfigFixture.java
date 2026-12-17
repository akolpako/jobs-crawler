package io.github.akolpako.jobscrawler.domain.fixture;

import io.github.akolpako.jobscrawler.domain.config.SourceConfig;
import io.github.akolpako.jobscrawler.domain.config.SourceLimits;
import io.github.akolpako.jobscrawler.domain.config.SourceLocation;
import java.util.Arrays;
import java.util.List;
import org.jspecify.annotations.Nullable;

public final class SourceConfigFixture {

    private String id = "jobsch";
    private boolean enabled = true;
    private List<String> keywords = List.of("java");
    private List<SourceLocation> locations = List.of();
    private int pagesPerQuery = 30;
    private int textsPerRun = 100;
    private long pauseMs = 1000;
    /** Off, so that tests starting several runs in a row are not held off; the cooldown tests turn it on. */
    private int minIntervalMinutes = 0;
    /** Large, so that only the budget tests run out of it. */
    private int requestsPerDay = 1000;

    private boolean cardCheck;

    private @Nullable Long version;

    private SourceConfigFixture() {}

    public static SourceConfigFixture create() {
        return new SourceConfigFixture();
    }

    public SourceConfigFixture withId(String id) {
        this.id = id;
        return this;
    }

    public SourceConfigFixture disabled() {
        this.enabled = false;
        return this;
    }

    public SourceConfigFixture withKeywords(String... keywords) {
        this.keywords = List.of(keywords);
        return this;
    }

    /** Locations not linked to a place. */
    public SourceConfigFixture withLocations(String... queries) {
        this.locations = Arrays.stream(queries).map(SourceLocation::of).toList();
        return this;
    }

    public SourceConfigFixture withLocations(SourceLocation... locations) {
        this.locations = List.of(locations);
        return this;
    }

    public SourceConfigFixture withPagesPerQuery(int pagesPerQuery) {
        this.pagesPerQuery = pagesPerQuery;
        return this;
    }

    public SourceConfigFixture withTextsPerRun(int textsPerRun) {
        this.textsPerRun = textsPerRun;
        return this;
    }

    public SourceConfigFixture withPauseMs(long pauseMs) {
        this.pauseMs = pauseMs;
        return this;
    }

    public SourceConfigFixture withMinIntervalMinutes(int minIntervalMinutes) {
        this.minIntervalMinutes = minIntervalMinutes;
        return this;
    }

    public SourceConfigFixture withRequestsPerDay(int requestsPerDay) {
        this.requestsPerDay = requestsPerDay;
        return this;
    }

    public SourceConfigFixture withCardCheck() {
        this.cardCheck = true;
        return this;
    }

    /** As a repository returns it; {@code null}, as before the first save, unless set. */
    public SourceConfigFixture withVersion(long version) {
        this.version = version;
        return this;
    }

    public SourceConfig build() {
        return new SourceConfig(
                id,
                enabled,
                keywords,
                locations,
                new SourceLimits(pagesPerQuery, textsPerRun, pauseMs, minIntervalMinutes, requestsPerDay),
                cardCheck,
                version);
    }
}
