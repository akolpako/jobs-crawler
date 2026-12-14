package io.github.akolpako.jobscrawler.application.evaluation;

import static io.github.akolpako.jobscrawler.application.fake.StoredVacancies.store;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;

import io.github.akolpako.jobscrawler.application.fake.FakeCriteriaRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeSettingsRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeVacancyRepository;
import io.github.akolpako.jobscrawler.application.fake.ForwardingCriteriaRepository;
import io.github.akolpako.jobscrawler.application.fake.MutableClock;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.CriteriaSaved;
import io.github.akolpako.jobscrawler.application.port.in.shared.SettingsNotConfiguredException;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CriteriaRepository;
import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.application.shared.PipelineClock;
import io.github.akolpako.jobscrawler.domain.assertion.VacancyAssert;
import io.github.akolpako.jobscrawler.domain.evaluation.Band;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria;
import io.github.akolpako.jobscrawler.domain.evaluation.CriteriaVersion;
import io.github.akolpako.jobscrawler.domain.evaluation.Rating;
import io.github.akolpako.jobscrawler.domain.evaluation.Score;
import io.github.akolpako.jobscrawler.domain.fixture.CriteriaFixture;
import io.github.akolpako.jobscrawler.domain.fixture.SettingsFixture;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyFixture;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

class CriteriaServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-15T08:00:00Z");
    private static final Criteria CHANGED =
            CriteriaFixture.create().withNotes("Be strict.").build();

    private final FakeCriteriaRepository criteria = new FakeCriteriaRepository();
    private final FakeSettingsRepository settings = new FakeSettingsRepository();
    private final FakeVacancyRepository vacancies = new FakeVacancyRepository();
    private final CriteriaService service =
            new CriteriaService(criteria, settings, vacancies, new PipelineClock(settings, new MutableClock(NOW)));

    @BeforeEach
    void configure() {
        settings.save(SettingsFixture.create().withReevaluateDays(60).build());
        criteria.insert(CriteriaFixture.create().firstVersion(Instant.parse("2026-11-01T08:00:00Z")));
    }

    @Nested
    class Weights {

        @Test
        void save_onlyWeightsChanged_scoresRatedVacanciesAgainWithoutReevaluation() {
            Vacancy rated = store(
                    vacancies,
                    VacancyFixture.create()
                            .withIdAndSource("a1")
                            .ratedAs(Rating.scored(List.of(1), List.of(), "Lead.", new Score(2, 63)), 1));
            Vacancy passed = store(
                    vacancies, VacancyFixture.create().withIdAndSource("a2").passed(1));

            CriteriaSaved saved =
                    service.save(CriteriaFixture.create().withPlusWeight(1, 6).build(), true);

            assertThat(saved)
                    .extracting(CriteriaSaved::reevaluated, CriteriaSaved::rescored)
                    .containsExactly(0, 2);
            VacancyAssert.assertThat(vacancies.get(rated))
                    .hasStatus(VacancyStatus.NEW)
                    .evaluation()
                    .hasCriteriaVersion(2)
                    .hasRating(Rating.scored(List.of(1), List.of(), "Lead.", new Score(6, 70)));
            VacancyAssert.assertThat(vacancies.get(passed))
                    .hasStatus(VacancyStatus.PASSED)
                    .evaluation()
                    .hasCriteriaVersion(2);
        }

        @Test
        void save_onlyWeightsChanged_leavesVacanciesOfOtherRulesAlone() {
            Vacancy rated = store(
                    vacancies,
                    VacancyFixture.create()
                            .withIdAndSource("a1")
                            .ratedAs(Rating.scored(List.of(1), List.of(), "Lead.", new Score(2, 63)), 1));
            service.save(CHANGED, false);
            Criteria changedAndHeavier = CriteriaFixture.create()
                    .withNotes("Be strict.")
                    .withPlusWeight(1, 6)
                    .build();

            CriteriaSaved saved = service.save(changedAndHeavier, true);

            assertThat(saved.rescored()).isZero();
            VacancyAssert.assertThat(vacancies.get(rated))
                    .evaluation()
                    .hasCriteriaVersion(1)
                    .hasScore(new Score(2, 63));
        }

        @Test
        void scoreUnscored_ratingStoredBeforeScores_scoresItWithItsVersion() {
            Vacancy legacy = store(
                    vacancies,
                    VacancyFixture.create()
                            .withIdAndSource("a1")
                            .ratedAs(new Rating("A", List.of(1, 2), List.of(3), "Lead.", null), 1));
            store(vacancies, VacancyFixture.create().withIdAndSource("a2").legacyWatched(1));

            int scored = service.scoreUnscored();

            assertThat(scored).isEqualTo(1);
            VacancyAssert.assertThat(vacancies.get(legacy))
                    .evaluation()
                    .hasCriteriaVersion(1)
                    .hasRating(Rating.scored(List.of(1, 2), List.of(3), "Lead.", new Score(4, 74)));
        }

        @Test
        void scoreUnscored_secondTime_scoresNothing() {
            store(
                    vacancies,
                    VacancyFixture.create()
                            .withIdAndSource("a1")
                            .ratedAs(new Rating("A", List.of(1), List.of(), "Lead.", null), 1));
            service.scoreUnscored();

            assertThat(service.scoreUnscored()).isZero();
        }
    }

    @Nested
    class Versions {

        @Test
        void save_noCriteriaYet_isVersionOne() {
            CriteriaService empty = new CriteriaService(
                    new FakeCriteriaRepository(),
                    settings,
                    vacancies,
                    new PipelineClock(settings, new MutableClock(NOW)));

            CriteriaSaved saved = empty.save(CHANGED, true);

            assertThat(saved.version()).isEqualTo(new CriteriaVersion(1, NOW, CHANGED));
        }

        @Test
        void save_changedCriteria_becomesActiveNextVersion() {
            service.save(CHANGED, false);

            assertThat(service.active()).contains(new CriteriaVersion(2, NOW, CHANGED));
        }

        @Test
        void versions_afterSave_newestFirst() {
            service.save(CHANGED, false);

            assertThat(service.versions()).extracting(CriteriaVersion::version).containsExactly(2, 1);
        }
    }

    @Nested
    class Reevaluation {

        static Stream<VacancyFixture> evaluated() {
            return Stream.of(
                    VacancyFixture.create().passed(1),
                    VacancyFixture.create().rated(Band.GREEN, 1),
                    VacancyFixture.create().filteredBy("language", "German C1", 1));
        }

        @ParameterizedTest
        @MethodSource("evaluated")
        void save_withReevaluation_sendsEvaluatedBackToFilters(VacancyFixture fixture) {
            Vacancy vacancy = store(vacancies, fixture);

            service.save(CHANGED, true);

            VacancyAssert.assertThat(vacancies.get(vacancy)).hasStatus(VacancyStatus.FETCHED);
        }

        @Test
        void save_withReevaluation_countsReturned() {
            store(vacancies, VacancyFixture.create().passed(1));
            store(vacancies, VacancyFixture.create().rated(Band.YELLOW, 1));

            CriteriaSaved saved = service.save(CHANGED, true);

            assertThat(saved.reevaluated()).isEqualTo(2);
        }

        @Test
        void save_withoutReevaluation_keepsEvaluated() {
            Vacancy vacancy = store(vacancies, VacancyFixture.create().passed(1));

            CriteriaSaved saved = service.save(CHANGED, false);

            assertThat(saved.reevaluated()).isZero();
            VacancyAssert.assertThat(vacancies.get(vacancy)).hasStatus(VacancyStatus.PASSED);
        }

        @Test
        void save_withReevaluation_keepsCompanyBlocked() {
            Vacancy vacancy = store(vacancies, VacancyFixture.create().companyBlocked());

            service.save(CHANGED, true);

            VacancyAssert.assertThat(vacancies.get(vacancy)).hasStatus(VacancyStatus.FILTERED);
        }

        @Test
        void save_withReevaluation_keepsDecided() {
            Vacancy vacancy = store(vacancies, VacancyFixture.create().decided(VacancyStatus.SHORTLISTED));

            service.save(CHANGED, true);

            VacancyAssert.assertThat(vacancies.get(vacancy)).hasStatus(VacancyStatus.SHORTLISTED);
        }

        @Test
        void save_withReevaluation_keepsPostedBeforeReevaluateDays() {
            Vacancy vacancy = store(
                    vacancies,
                    VacancyFixture.create()
                            .withPostedAt(LocalDate.of(2026, 9, 15))
                            .passed(1));

            service.save(CHANGED, true);

            VacancyAssert.assertThat(vacancies.get(vacancy)).hasStatus(VacancyStatus.PASSED);
        }

        @Test
        void save_withReevaluation_returnsPostedOnLastDay() {
            Vacancy vacancy = store(
                    vacancies,
                    VacancyFixture.create()
                            .withPostedAt(LocalDate.of(2026, 9, 16))
                            .passed(1));

            service.save(CHANGED, true);

            VacancyAssert.assertThat(vacancies.get(vacancy)).hasStatus(VacancyStatus.FETCHED);
        }

        @Test
        void save_withReevaluation_undatedCountsFromDiscovery() {
            Vacancy vacancy = store(
                    vacancies,
                    VacancyFixture.create()
                            .withPostedAt(null)
                            .withDiscoveredAt(Instant.parse("2026-08-01T08:00:00Z"))
                            .passed(1));

            service.save(CHANGED, true);

            VacancyAssert.assertThat(vacancies.get(vacancy)).hasStatus(VacancyStatus.PASSED);
        }

        @Test
        void reevaluationCount_mixedVacancies_countsThoseASaveReturns() {
            store(vacancies, VacancyFixture.create().passed(1));
            store(vacancies, VacancyFixture.create().companyBlocked());
            store(
                    vacancies,
                    VacancyFixture.create()
                            .withPostedAt(LocalDate.of(2026, 1, 5))
                            .rated(Band.GREEN, 1));
            store(vacancies, VacancyFixture.create().fetched());

            int count = service.reevaluationCount();

            assertThat(count).isEqualTo(1);
        }

        @Test
        void reevaluationCount_changedRules_countsByGivenWindow() {
            store(
                    vacancies,
                    VacancyFixture.create()
                            .withPostedAt(LocalDate.of(2026, 11, 1))
                            .passed(1));
            store(
                    vacancies,
                    VacancyFixture.create()
                            .withIdAndSource("a2")
                            .withPostedAt(LocalDate.of(2026, 10, 1))
                            .rated(Band.GREEN, 1));

            int count = service.reevaluationCount(CHANGED, 30);

            assertThat(count).isEqualTo(1);
        }

        @Test
        void reevaluationCount_sameRulesAsActive_isZero() {
            store(vacancies, VacancyFixture.create().passed(1));

            int count = service.reevaluationCount(
                    CriteriaFixture.create().withPlusWeight(1, 6).build(), 60);

            assertThat(count).isZero();
        }

        @Test
        void save_noSettings_throws() {
            CriteriaService withoutSettings = new CriteriaService(
                    criteria,
                    new FakeSettingsRepository(),
                    vacancies,
                    new PipelineClock(settings, new MutableClock(NOW)));

            assertThatThrownBy(() -> withoutSettings.save(CHANGED, true))
                    .isInstanceOf(SettingsNotConfiguredException.class);
        }

        @Test
        void save_givenDaysWithoutSettings_sendsBackPostedWithinThem() {
            Vacancy recent = store(
                    vacancies,
                    VacancyFixture.create()
                            .withPostedAt(LocalDate.of(2026, 11, 1))
                            .passed(1));
            Vacancy older = store(
                    vacancies,
                    VacancyFixture.create()
                            .withIdAndSource("a2")
                            .withPostedAt(LocalDate.of(2026, 10, 1))
                            .rated(Band.GREEN, 1));

            CriteriaSaved saved = withoutSettings().save(CHANGED, 30);

            assertThat(saved)
                    .extracting(s -> s.version().version(), CriteriaSaved::reevaluated)
                    .containsExactly(2, 1);
            VacancyAssert.assertThat(vacancies.get(recent)).hasStatus(VacancyStatus.FETCHED);
            VacancyAssert.assertThat(vacancies.get(older)).hasStatus(VacancyStatus.NEW);
        }

        @Test
        void save_givenDaysOnEmptyStore_isVersionOne() {
            FakeCriteriaRepository empty = new FakeCriteriaRepository();
            CriteriaService service = new CriteriaService(
                    empty, new FakeSettingsRepository(), vacancies, new PipelineClock(settings, new MutableClock(NOW)));

            CriteriaSaved saved = service.save(CHANGED, 60);

            assertThat(saved)
                    .extracting(s -> s.version().version(), CriteriaSaved::reevaluated)
                    .containsExactly(1, 0);
        }

        @Test
        void saveOver_noSettings_throws() {
            CriteriaService service = withoutSettings();

            assertThatThrownBy(() -> service.saveOver(1, CHANGED, true))
                    .isInstanceOf(SettingsNotConfiguredException.class);
        }

        private CriteriaService withoutSettings() {
            return new CriteriaService(
                    criteria,
                    new FakeSettingsRepository(),
                    vacancies,
                    new PipelineClock(settings, new MutableClock(NOW)));
        }

        @Test
        void save_noSettings_storesNoVersion() {
            CriteriaService withoutSettings = new CriteriaService(
                    criteria,
                    new FakeSettingsRepository(),
                    vacancies,
                    new PipelineClock(settings, new MutableClock(NOW)));

            catchThrowable(() -> withoutSettings.save(CHANGED, true));

            assertThat(criteria.findAll()).extracting(CriteriaVersion::version).isEqualTo(List.of(1));
        }
    }

    @Nested
    class SaveOver {

        @Test
        void saveOver_activeVersion_savesWithReevaluation() {
            Vacancy passed = store(
                    vacancies, VacancyFixture.create().withIdAndSource("a1").passed(1));

            CriteriaSaved saved = service.saveOver(1, CHANGED, true);

            assertThat(saved)
                    .extracting(s -> s.version().version(), CriteriaSaved::reevaluated)
                    .containsExactly(2, 1);
            VacancyAssert.assertThat(vacancies.get(passed)).hasStatus(VacancyStatus.FETCHED);
        }

        @Test
        void saveOver_olderVersion_throwsConcurrentUpdate() {
            service.save(CHANGED, false);

            assertThatThrownBy(() -> service.saveOver(
                            1, CriteriaFixture.create().withNotes("Be kind.").build(), true))
                    .isInstanceOf(ConcurrentUpdateException.class)
                    .hasMessage("Criteria changed since they were read");
            assertThat(criteria.findAll()).extracting(CriteriaVersion::version).containsExactly(2, 1);
        }

        @Test
        void saveOver_anotherInstanceSavesFirst_throwsConcurrentUpdate() {
            CriteriaService behind = new CriteriaService(
                    new AnotherInstanceSavesFirst(criteria),
                    settings,
                    vacancies,
                    new PipelineClock(settings, new MutableClock(NOW)));

            assertThatThrownBy(() -> behind.saveOver(1, CHANGED, true))
                    .isInstanceOf(ConcurrentUpdateException.class)
                    .hasMessage("Another save of the criteria came first");
        }

        @Test
        void saveOver_withoutReevaluation_keepsEvaluatedVacancies() {
            Vacancy passed = store(
                    vacancies, VacancyFixture.create().withIdAndSource("a1").passed(1));

            CriteriaSaved saved = service.saveOver(1, CHANGED, false);

            assertThat(saved.reevaluated()).isZero();
            VacancyAssert.assertThat(vacancies.get(passed)).hasStatus(VacancyStatus.PASSED);
        }
    }

    private static final class AnotherInstanceSavesFirst extends ForwardingCriteriaRepository {

        AnotherInstanceSavesFirst(CriteriaRepository delegate) {
            super(delegate);
        }

        @Override
        public void insert(CriteriaVersion version) {
            super.insert(version);
            super.insert(version);
        }
    }
}
