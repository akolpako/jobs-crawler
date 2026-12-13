package io.github.akolpako.jobscrawler;

import io.github.akolpako.jobscrawler.application.port.out.run.RunRepository;
import io.github.akolpako.jobscrawler.domain.fixture.RunFixture;
import io.github.akolpako.jobscrawler.domain.run.RunCounters;
import io.github.akolpako.jobscrawler.domain.run.RunMark;
import io.github.akolpako.jobscrawler.domain.run.RunTrigger;
import java.time.Instant;

/**
 * The collection runs of the end-to-end tests of Collect and Digest, stored on request only, so the strip and the
 * sources of the other screens stay as {@link E2eData} leaves them. Two launches on 13 Nov 2026: a scheduled one in
 * which jobs.ch ran out of its text budget and of the pages of a query while swissdevjobs ended plain, and an earlier
 * dry run of jobs.ch by hand, and before it a scheduled LinkedIn run the site stopped with its check. Only that one
 * is a problem: Collect shows it as a warning.
 */
final class E2eRuns {

    private static final Instant SCHEDULED_AT = Instant.parse("2026-11-13T06:00:00Z");
    private static final Instant THROTTLED_AT = Instant.parse("2026-11-13T04:00:00Z");
    private static final Instant DRY_RUN_AT = Instant.parse("2026-11-13T05:10:00Z");

    private final RunRepository runs;

    E2eRuns(RunRepository runs) {
        this.runs = runs;
    }

    void seed() {
        runs.insert(RunFixture.collect()
                .withSource("linkedin")
                .withLaunchId("e2e-throttled")
                .withTrigger(RunTrigger.SCHEDULE)
                .startedAt(THROTTLED_AT)
                .withCounters(new RunCounters(25, 6, 0, 0, 0, 0, 0, 0, 0, 0))
                .withMarks(RunMark.THROTTLED)
                .withErrors("LinkedIn search 'Java' page 0: HTTP 429")
                .succeededAt(THROTTLED_AT.plusSeconds(40))
                .build());
        runs.insert(RunFixture.collect()
                .withLaunchId("e2e-dry")
                .dryRun()
                .startedAt(DRY_RUN_AT)
                .withCounters(new RunCounters(48, 12, 3, 0, 0, 4, 0, 0, 0, 0))
                .succeededAt(DRY_RUN_AT.plusSeconds(25))
                .build());
        runs.insert(RunFixture.collect()
                .withLaunchId("e2e-scheduled")
                .withTrigger(RunTrigger.SCHEDULE)
                .startedAt(SCHEDULED_AT)
                .withCounters(new RunCounters(124, 31, 9, 22, 30, 41, 2, 0, 0, 0))
                .withMarks(RunMark.LIMIT, RunMark.PAGE_CAP)
                .succeededAt(SCHEDULED_AT.plusSeconds(312))
                .build());
        runs.insert(RunFixture.collect()
                .withSource("swissdevjobs")
                .withLaunchId("e2e-scheduled")
                .withTrigger(RunTrigger.SCHEDULE)
                .startedAt(SCHEDULED_AT.plusSeconds(315))
                .withCounters(new RunCounters(17, 4, 1, 3, 3, 7, 0, 0, 0, 0))
                .succeededAt(SCHEDULED_AT.plusSeconds(352))
                .build());
    }
}
