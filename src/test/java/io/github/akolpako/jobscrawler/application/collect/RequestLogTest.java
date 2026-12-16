package io.github.akolpako.jobscrawler.application.collect;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.application.fake.MutableClock;
import io.github.akolpako.jobscrawler.application.port.out.collect.SearchPage;
import io.github.akolpako.jobscrawler.application.port.out.collect.SiteAnswer;
import io.github.akolpako.jobscrawler.domain.config.SearchQuery;
import io.github.akolpako.jobscrawler.domain.fixture.SourceRequestFixture;
import io.github.akolpako.jobscrawler.domain.run.RequestOutcome;
import io.github.akolpako.jobscrawler.domain.run.SourceRequest;
import io.github.akolpako.jobscrawler.domain.run.WaitReason;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class RequestLogTest {

    private static final Instant NOW = Instant.parse("2026-11-14T08:00:00Z");

    private final MutableClock clock = new MutableClock(NOW);
    private final RequestLog requests = new RequestLog(clock);

    private String textAnsweredThenEmployerPage() {
        clock.advance(Duration.ofMillis(300));
        requests.answered(SiteAnswer.of(200, null));
        clock.advance(Duration.ofSeconds(5));
        return "Java and Spring.";
    }

    private SearchPage refusedLastPage() {
        requests.answered(SiteAnswer.of(400, null));
        return new SearchPage(List.of(), true);
    }

    @Test
    void send_workAfterTheAnswer_countsTheTimeUntilTheAnswer() {
        requests.send(SiteRequest.posting("a1", this::textAnsweredThenEmployerPage, text -> false), 1);

        assertThat(requests.requests())
                .containsExactly(SourceRequestFixture.create()
                        .ofPosting("a1")
                        .sentAt(NOW, 300)
                        .answered(200, RequestOutcome.OK)
                        .withHeaders(null, null, null)
                        .withSetCookieNames()
                        .build());
    }

    @Test
    void send_errorStatusThatEndsThePaging_staysAnErrorWithoutCards() {
        requests.send(SiteRequest.search(new SearchQuery("java", "Bern"), 3, this::refusedLastPage), 1);

        assertThat(requests.requests())
                .containsExactly(SourceRequestFixture.create()
                        .ofSearch("java", "Bern", 3)
                        .sentAt(NOW, 0)
                        .answered(400, RequestOutcome.ERROR)
                        .withHeaders(null, null, null)
                        .withSetCookieNames()
                        .build());
    }

    @Test
    void send_answerThatThePostingIsNotOpen_isGone() {
        requests.send(SiteRequest.posting("a1", () -> false, open -> !open), 1);

        assertThat(requests.requests())
                .singleElement()
                .extracting(SourceRequest::outcome)
                .isEqualTo(RequestOutcome.GONE);
    }

    @Test
    void send_plannedAttempt_leavesNoNextOne() {
        SiteRequest<String> request = SiteRequest.posting("a1", () -> "Java", text -> false);
        requests.plan(request, 1, WaitReason.PAUSE, Duration.ofSeconds(1));

        requests.send(request, 1);

        assertThat(requests.next()).isNull();
    }
}
