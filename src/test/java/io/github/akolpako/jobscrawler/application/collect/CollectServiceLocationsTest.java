package io.github.akolpako.jobscrawler.application.collect;

import io.github.akolpako.jobscrawler.application.fake.FakeVacancySource;
import io.github.akolpako.jobscrawler.application.fake.SourceRequestsAssert;
import io.github.akolpako.jobscrawler.application.fake.StoredVacancies;
import io.github.akolpako.jobscrawler.application.port.in.collect.CollectCommand;
import io.github.akolpako.jobscrawler.domain.assertion.RunsAssert;
import io.github.akolpako.jobscrawler.domain.fixture.SourceConfigFixture;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyFixture;
import io.github.akolpako.jobscrawler.domain.run.RunCounters;
import io.github.akolpako.jobscrawler.domain.run.RunMark;
import io.github.akolpako.jobscrawler.domain.run.RunStatus;
import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class CollectServiceLocationsTest extends CollectHarness {

    private static final String REFUSED = "Atlantis";
    private static final String SEARCHABLE = "Zürich";
    private static final String WAITING = "v1";
    private static final String REFUSAL_TEXT =
            FakeVacancySource.refusal(REFUSED).in(MainLanguage.EN);

    @BeforeEach
    void sourceRefusesOneLocation() {
        jobsch.withRefusedLocations(REFUSED);
    }

    private void searchIn(String... locations) {
        sourceConfigs.replace(SourceConfigFixture.create()
                .withId("jobsch")
                .withKeywords("java")
                .withLocations(locations)
                .build());
    }

    @Test
    void start_twoKeywordsInARefusedLocation_writesTheRefusalOnce() {
        sourceConfigs.replace(SourceConfigFixture.create()
                .withId("jobsch")
                .withKeywords("java", "kotlin")
                .withLocations(REFUSED, SEARCHABLE)
                .build());

        List<String> runIds = service().start(CollectCommand.ALL);

        RunsAssert.assertThat(runsOf(runIds)).singleElement().hasErrors(REFUSAL_TEXT);
        SourceRequestsAssert.assertThat(jobsch).hasSearched("java@" + SEARCHABLE + " 0", "kotlin@" + SEARCHABLE + " 0");
    }

    @Test
    void start_oneOfTwoLocationsRefused_searchesOnlyTheOther() {
        searchIn(REFUSED, SEARCHABLE);

        service().start(CollectCommand.ALL);

        SourceRequestsAssert.assertThat(jobsch).hasSearched("java@" + SEARCHABLE + " 0");
    }

    @Test
    void start_oneOfTwoLocationsRefused_writesTheRefusalAndSpendsNoRequestOnIt() {
        searchIn(REFUSED, SEARCHABLE);

        List<String> runIds = service().start(CollectCommand.ALL);

        RunsAssert.assertThat(runsOf(runIds))
                .singleElement()
                .hasStatus(RunStatus.OK)
                .hasErrors(REFUSAL_TEXT)
                .hasMarks()
                .hasCounters(new RunCounters(0, 0, 0, 0, 0, 1, 0, 0, 0, 0, null));
    }

    @Test
    void start_everyLocationRefusedAndNothingWaits_sendsNoRequestAndIsSkipped() {
        searchIn(REFUSED);

        List<String> runIds = service().start(CollectCommand.ALL);

        SourceRequestsAssert.assertThat(jobsch).hasNoRequests();
        RunsAssert.assertThat(runsOf(runIds))
                .singleElement()
                .hasStatus(RunStatus.OK)
                .hasErrors(REFUSAL_TEXT)
                .hasMarks(RunMark.SKIPPED);
    }

    @Test
    void start_everyLocationRefusedAndATextWaits_fetchesOnlyTheText() {
        searchIn(REFUSED);
        StoredVacancies.store(vacancies, VacancyFixture.create().discovered());
        jobsch.withText(WAITING, "Java and Spring.");

        service().start(CollectCommand.ALL);

        SourceRequestsAssert.assertThat(jobsch).hasSearched().hasFetchedTexts(WAITING);
    }
}
