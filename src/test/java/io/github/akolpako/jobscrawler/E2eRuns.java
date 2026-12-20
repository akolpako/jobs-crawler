package io.github.akolpako.jobscrawler;

import io.github.akolpako.jobscrawler.application.port.out.run.RunRepository;
import io.github.akolpako.jobscrawler.domain.fixture.NextAttemptFixture;
import io.github.akolpako.jobscrawler.domain.fixture.RunFixture;
import io.github.akolpako.jobscrawler.domain.fixture.SourceRequestFixture;
import io.github.akolpako.jobscrawler.domain.run.CardCheckOutcome;
import io.github.akolpako.jobscrawler.domain.run.RequestOutcome;
import io.github.akolpako.jobscrawler.domain.run.RunCounters;
import io.github.akolpako.jobscrawler.domain.run.RunMark;
import io.github.akolpako.jobscrawler.domain.run.RunStage;
import io.github.akolpako.jobscrawler.domain.run.RunTrigger;
import java.time.Instant;

/**
 * The collection runs of the end-to-end tests of Collect and Digest, stored on request only, so the strip and the
 * sources of the other screens stay as {@link E2eData} leaves them. Two launches on 13 Nov 2026: a scheduled one in
 * which jobs.ch ran out of its text budget and of the pages of a query, its card check stopped at its limit of time,
 * while swissdevjobs ended plain, and an earlier dry run of jobs.ch by hand, and before it a scheduled LinkedIn run
 * the site stopped with its check. Only that one is a problem: Collect shows it as a warning.
 *
 * <p>{@link #seedWaiting} stores another one apart from them: a LinkedIn run that goes, refused twice on one page.
 * {@link #seedAgent} stores the runs of Evaluate: a rating step of the agent and, after it, a filter step that succeeded
 * though two of its answers were refused.
 */
final class E2eRuns {

    private static final Instant SCHEDULED_AT = Instant.parse("2026-11-13T06:00:00Z");
    private static final Instant THROTTLED_AT = Instant.parse("2026-11-13T04:00:00Z");
    private static final Instant DRY_RUN_AT = Instant.parse("2026-11-13T05:10:00Z");
    private static final Instant AGENT_RATING_AT = Instant.parse("2026-11-13T06:40:00Z");
    private static final Instant AGENT_FILTER_AT = Instant.parse("2026-11-13T07:15:00Z");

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
                .withCounters(new RunCounters(25, 6, 0, 0, 0, 0, 0, 0, 0, 0, null))
                .withMarks(RunMark.THROTTLED)
                .withErrors("LinkedIn search 'Java' page 0: HTTP 429")
                .succeededAt(THROTTLED_AT.plusSeconds(40))
                .build());
        runs.insert(RunFixture.collect()
                .withLaunchId("e2e-dry")
                .dryRun()
                .startedAt(DRY_RUN_AT)
                .withCounters(new RunCounters(48, 12, 3, 0, 0, 4, 0, 0, 0, 0, null))
                .succeededAt(DRY_RUN_AT.plusSeconds(25))
                .build());
        runs.insert(RunFixture.collect()
                .withLaunchId("e2e-scheduled")
                .withTrigger(RunTrigger.SCHEDULE)
                .startedAt(SCHEDULED_AT)
                .withCounters(new RunCounters(124, 31, 9, 22, 30, 41, 2, 0, 0, 0, null))
                .withMarks(RunMark.LIMIT, RunMark.PAGE_CAP)
                .withCardCheck()
                .withCardModel("claude-haiku-4-5")
                .withCardCounters(22, 6, 3, 1)
                .withUsage("claude-haiku-4-5", "0.0197")
                .withCardOutcome(CardCheckOutcome.LIMIT_TIME)
                .succeededAt(SCHEDULED_AT.plusSeconds(312))
                .build());
        runs.insert(RunFixture.collect()
                .withSource("swissdevjobs")
                .withLaunchId("e2e-scheduled")
                .withTrigger(RunTrigger.SCHEDULE)
                .startedAt(SCHEDULED_AT.plusSeconds(315))
                .withCounters(new RunCounters(17, 4, 1, 3, 3, 7, 0, 0, 0, 0, null))
                .succeededAt(SCHEDULED_AT.plusSeconds(352))
                .build());
    }

    void seedAgent() {
        runs.insert(RunFixture.evaluation(RunStage.RATING)
                .startedAt(AGENT_RATING_AT)
                .withCounters(RunCounters.evaluation(72, 72, 10))
                .succeededAt(AGENT_RATING_AT.plusSeconds(420))
                .build());
        runs.insert(RunFixture.evaluation(RunStage.FILTER)
                .startedAt(AGENT_FILTER_AT)
                .withCounters(RunCounters.evaluation(37, 37, 6))
                .withErrors(
                        "Vacancies not in the batch or already submitted: [665f0000000000000000a001]; nothing was"
                                + " stored. The batch still waits for: [665f0000000000000000a002,"
                                + " 665f0000000000000000a003]",
                        "Unknown plus numbers: [7]")
                .succeededAt(AGENT_FILTER_AT.plusSeconds(180))
                .build());
    }

    /**
     * A LinkedIn run started by hand two minutes ago: the first page found ten cards, the second one was answered
     * twice with the site's check, and its third attempt goes in two minutes. The times are of now, so that the server
     * counts a real wait.
     */
    void seedWaiting() {
        Instant now = Instant.now();
        Instant startedAt = now.minusSeconds(120);
        runs.insert(RunFixture.collect()
                .withSource("linkedin")
                .withLaunchId("e2e-waiting")
                .startedAt(startedAt)
                .withCounters(new RunCounters(10, 4, 1, 3, 0, 3, 0, 0, 0, 0, null))
                .withJournal(
                        SourceRequestFixture.create()
                                .ofSearch("Java", "Zurich", 1)
                                .sentAt(startedAt.plusSeconds(1), 640)
                                .withSetCookieNames()
                                .withFound(10)
                                .build(),
                        SourceRequestFixture.create()
                                .withN(2)
                                .ofSearch("Java", "Zurich", 2)
                                .sentAt(startedAt.plusSeconds(4), 310)
                                .answered(429, RequestOutcome.THROTTLED)
                                .build(),
                        SourceRequestFixture.create()
                                .withN(3)
                                .ofSearch("Java", "Zurich", 2)
                                .withAttempt(2)
                                .sentAt(startedAt.plusSeconds(64), 290)
                                .answered(429, RequestOutcome.THROTTLED)
                                .build())
                .waitingFor(NextAttemptFixture.create()
                        .ofSearch("Java", "Zurich", 2)
                        .withAttempt(3)
                        .at(now.plusSeconds(120))
                        .build())
                .build());
    }
}
