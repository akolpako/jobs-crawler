package io.github.akolpako.jobscrawler.application.run;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.application.fake.FakeRunRepository;
import io.github.akolpako.jobscrawler.application.port.in.run.RunRequests;
import io.github.akolpako.jobscrawler.application.port.out.shared.Paging;
import io.github.akolpako.jobscrawler.application.port.out.shared.ResultPage;
import io.github.akolpako.jobscrawler.domain.fixture.NextAttemptFixture;
import io.github.akolpako.jobscrawler.domain.fixture.RunFixture;
import io.github.akolpako.jobscrawler.domain.fixture.SourceRequestFixture;
import io.github.akolpako.jobscrawler.domain.run.NextAttempt;
import io.github.akolpako.jobscrawler.domain.run.Run;
import io.github.akolpako.jobscrawler.domain.run.RunState;
import io.github.akolpako.jobscrawler.domain.run.SourceRequest;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;

class RunQueryServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-14T08:01:00Z");
    private static final SourceRequest FIRST =
            SourceRequestFixture.create().withN(1).build();
    private static final SourceRequest SECOND =
            SourceRequestFixture.create().withN(2).build();
    private static final SourceRequest THIRD =
            SourceRequestFixture.create().withN(3).build();

    private final FakeRunRepository runs = new FakeRunRepository();
    private final RunQueryService service = new RunQueryService(runs, Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void requests_waitingRun_givesItsStateAndTheTimeItWasRead() {
        NextAttempt next = NextAttemptFixture.create().build();
        Run run = runs.insert(RunFixture.collect().waitingFor(next).build());

        assertThat(service.requests(run.id(), new Paging(0, 2)))
                .get()
                .extracting(RunRequests::state, RunRequests::readAt)
                .containsExactly(new RunState.Running(next, false), NOW);
    }

    @Test
    void requests_firstPage_givesTheNewestFirst() {
        Run run = stored();

        assertThat(service.requests(run.id(), new Paging(0, 2)))
                .map(RunRequests::requests)
                .contains(new ResultPage<>(List.of(THIRD, SECOND), new Paging(0, 2), 3));
    }

    @Test
    void requests_lastPage_givesTheOldest() {
        Run run = stored();

        assertThat(service.requests(run.id(), new Paging(1, 2)))
                .map(RunRequests::requests)
                .contains(new ResultPage<>(List.of(FIRST), new Paging(1, 2), 3));
    }

    @Test
    void requests_pageAfterTheLast_isEmptyWithTheTotal() {
        Run run = stored();

        assertThat(service.requests(run.id(), new Paging(2, 2)))
                .map(RunRequests::requests)
                .contains(new ResultPage<>(List.of(), new Paging(2, 2), 3));
    }

    @Test
    void requests_unknownRun_isEmpty() {
        assertThat(service.requests("r9", new Paging(0, 2))).isEmpty();
    }

    private Run stored() {
        return runs.insert(
                RunFixture.collect().withJournal(FIRST, SECOND, THIRD).build());
    }
}
