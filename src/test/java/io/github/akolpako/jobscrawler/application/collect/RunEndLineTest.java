package io.github.akolpako.jobscrawler.application.collect;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.domain.fixture.RunFixture;
import io.github.akolpako.jobscrawler.domain.run.Run;
import io.github.akolpako.jobscrawler.domain.run.RunCounters;
import io.github.akolpako.jobscrawler.domain.run.RunMark;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class RunEndLineTest {

    private static final RunCounters COUNTED = new RunCounters(120, 15, 7, 8, 6, 23, 1, 2, 0, 0, null);

    @Test
    void of_succeededWithMarks_listsCountersAndMarks() {
        Run run = RunFixture.collect()
                .withCounters(COUNTED)
                .withMarks(RunMark.PAGE_CAP, RunMark.LIMIT)
                .succeeded()
                .build();

        String line = RunEndLine.of(run);

        assertThat(line)
                .isEqualTo("Collect run unsaved of jobsch ended ok in 60 s: found 120, new 15, "
                        + "title rejected 7, saved 8, fetched 6, merged 2, closed 1, requests 23; "
                        + "marks limit, page_cap; errors 0");
    }

    @Test
    void of_failedDryRun_saysDryRunAndCountsErrors() {
        Run run = RunFixture.collect()
                .dryRun()
                .withCounters(COUNTED)
                .failedAt(Instant.parse("2026-11-14T08:00:05Z"), "jobs.ch answered 503")
                .build();

        String line = RunEndLine.of(run);

        assertThat(line)
                .isEqualTo(
                        "Collect run unsaved of jobsch ended failed (dry run) in 5 s: found 120, new 15, "
                                + "title rejected 7, saved 8, fetched 6, merged 2, closed 1, requests 23; marks none; errors 1");
    }

    @Test
    void of_stoppedRun_namesTheStop() {
        Run run = RunFixture.collect()
                .withCounters(COUNTED)
                .stopRequested()
                .succeeded()
                .build();

        String line = RunEndLine.of(run);

        assertThat(line)
                .isEqualTo("Collect run unsaved of jobsch ended ok, stopped by the user, in 60 s: found 120, new 15, "
                        + "title rejected 7, saved 8, fetched 6, merged 2, closed 1, requests 23; "
                        + "marks stopped; errors 0");
    }
}
