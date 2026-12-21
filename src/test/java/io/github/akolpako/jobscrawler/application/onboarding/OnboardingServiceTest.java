package io.github.akolpako.jobscrawler.application.onboarding;

import static io.github.akolpako.jobscrawler.application.fake.StoredVacancies.store;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;

import io.github.akolpako.jobscrawler.application.collect.SourceAdapters;
import io.github.akolpako.jobscrawler.application.collect.SourceUsage;
import io.github.akolpako.jobscrawler.application.config.ConfigurationService;
import io.github.akolpako.jobscrawler.application.evaluation.CriteriaService;
import io.github.akolpako.jobscrawler.application.fake.FakeCountryPresets;
import io.github.akolpako.jobscrawler.application.fake.FakeCriteriaRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeLimitResets;
import io.github.akolpako.jobscrawler.application.fake.FakePlaceRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeRequestBudget;
import io.github.akolpako.jobscrawler.application.fake.FakeRunRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeSettingsRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeSourceConfigRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeTownRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeVacancyRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeVacancySource;
import io.github.akolpako.jobscrawler.application.fake.ForwardingSettingsRepository;
import io.github.akolpako.jobscrawler.application.fake.MutableClock;
import io.github.akolpako.jobscrawler.application.place.PlaceService;
import io.github.akolpako.jobscrawler.application.place.PlaceStores;
import io.github.akolpako.jobscrawler.application.place.SourceNames;
import io.github.akolpako.jobscrawler.application.port.in.onboarding.CriteriaDraft;
import io.github.akolpako.jobscrawler.application.port.in.onboarding.HardRuleDraft;
import io.github.akolpako.jobscrawler.application.port.in.onboarding.InvalidPartException;
import io.github.akolpako.jobscrawler.application.port.in.onboarding.Onboarded;
import io.github.akolpako.jobscrawler.application.port.in.onboarding.Onboarding;
import io.github.akolpako.jobscrawler.application.port.in.onboarding.OnboardingStatus;
import io.github.akolpako.jobscrawler.application.port.in.onboarding.RuleDraft;
import io.github.akolpako.jobscrawler.application.port.in.onboarding.SourceChoice;
import io.github.akolpako.jobscrawler.application.port.out.config.SettingsRepository;
import io.github.akolpako.jobscrawler.application.shared.PipelineClock;
import io.github.akolpako.jobscrawler.domain.assertion.VacancyAssert;
import io.github.akolpako.jobscrawler.domain.config.Schedule;
import io.github.akolpako.jobscrawler.domain.config.Settings;
import io.github.akolpako.jobscrawler.domain.config.SourceConfig;
import io.github.akolpako.jobscrawler.domain.config.SourceLocation;
import io.github.akolpako.jobscrawler.domain.config.TitleRules;
import io.github.akolpako.jobscrawler.domain.duplicate.DuplicateWords;
import io.github.akolpako.jobscrawler.domain.evaluation.CriteriaVersion;
import io.github.akolpako.jobscrawler.domain.fixture.CountryPresetFixture;
import io.github.akolpako.jobscrawler.domain.fixture.CriteriaFixture;
import io.github.akolpako.jobscrawler.domain.fixture.SettingsFixture;
import io.github.akolpako.jobscrawler.domain.fixture.SourceConfigFixture;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyFixture;
import io.github.akolpako.jobscrawler.domain.place.Place;
import io.github.akolpako.jobscrawler.domain.shared.IllegalTransitionException;
import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class OnboardingServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-15T08:00:00Z");
    private static final CriteriaDraft CRITERIA = new CriteriaDraft(
            List.of(new HardRuleDraft("level", "Level", "Junior only.", null, null, List.of())),
            List.of(new RuleDraft(1, "Kotlin in the stack.", 3, null)),
            List.of(new RuleDraft(1, "Mostly frontend.", -2, null)),
            "");
    private static final Onboarding ONBOARDING = new Onboarding(
            "ru",
            "Europe/Berlin",
            List.of("ch"),
            List.of("java", "spring boot"),
            List.of("java", "developer"),
            List.of("junior", "praktik*"),
            CRITERIA,
            List.of(new SourceChoice("linkedin", true), new SourceChoice("jobsch", false)),
            true);

    private static final HardRuleDraft COUNTRY_RULE =
            new HardRuleDraft("country", "Country", "Outside Switzerland.", null, null, List.of("ch"));

    private final FakeSourceConfigRepository sources = new FakeSourceConfigRepository();
    private final FakeCriteriaRepository criteria = new FakeCriteriaRepository();
    private final FakeVacancyRepository vacancies = new FakeVacancyRepository();
    private final FakePlaceRepository places = new FakePlaceRepository();
    private final FakeSettingsRepository settings = new FakeSettingsRepository();
    private final MutableClock clock = new MutableClock(NOW);

    @BeforeEach
    void storeSources() {
        sources.save(SourceConfigFixture.create()
                .withId("jobsch")
                .disabled()
                .withRequestsPerDay(300)
                .build());
        sources.save(SourceConfigFixture.create()
                .withId("linkedin")
                .disabled()
                .withKeywords("kotlin")
                .build());
    }

    private OnboardingService serviceOver(SettingsRepository stored) {
        PipelineClock pipelineClock = new PipelineClock(stored, clock);
        ConfigurationService configure = new ConfigurationService(
                stored,
                sources,
                new SourceAdapters(List.of(
                        new FakeVacancySource("jobsch").withCountries("CH"), new FakeVacancySource("linkedin"))),
                new SourceUsage(
                        new FakeRunRepository(),
                        new FakeRequestBudget(),
                        new FakeLimitResets(),
                        pipelineClock,
                        vacancies),
                places);
        PlaceService placeService = new PlaceService(
                new PlaceStores(places, vacancies, sources),
                new FakeTownRepository().downloads(places, clock),
                new SourceNames(Map.of()),
                clock);
        return new OnboardingService(
                new OnboardingStores(stored, sources, vacancies),
                configure,
                new CriteriaService(criteria, stored, vacancies, pipelineClock),
                placeService,
                new FakeCountryPresets(
                        CountryPresetFixture.ch().build(),
                        CountryPresetFixture.es().build()));
    }

    private OnboardingService service() {
        return serviceOver(settings);
    }

    private static Onboarding in(List<String> countries, String zone) {
        return new Onboarding(
                "en",
                zone,
                countries,
                List.of("java"),
                List.of(),
                List.of(),
                CRITERIA,
                List.of(new SourceChoice("linkedin", true), new SourceChoice("jobsch", false)),
                false);
    }

    private static Onboarding withHardRule(HardRuleDraft rule) {
        return new Onboarding(
                "en",
                "Europe/Zurich",
                List.of("CH"),
                List.of("java"),
                List.of(),
                List.of(),
                new CriteriaDraft(List.of(rule), List.of(new RuleDraft(1, "Kotlin.", 3, null)), List.of(), ""),
                List.of(new SourceChoice("linkedin", true)),
                false);
    }

    private static List<String> concat(List<String> defaults, String... added) {
        return Stream.concat(defaults.stream(), Stream.of(added)).toList();
    }

    private String switzerlandId() {
        return places.findAll().getFirst().id();
    }

    @Nested
    class EmptyStore {

        @Test
        void onboard_writesSettingsWithDefaultsLast() {
            Onboarded onboarded = service().onboard(ONBOARDING);

            assertThat(onboarded.settings())
                    .isEqualTo(SettingsFixture.create()
                            .withTitleRules(new TitleRules(
                                    List.of("java", "developer"), List.of("junior", "praktik*"), List.of()))
                            .withCompanySuffixes("AG", "SA", "GmbH", "Ltd", "Inc", "(Schweiz)")
                            .withReevaluateDays(60)
                            .withDedupThreshold(0.9)
                            .withDedupWords(DuplicateWords.defaults())
                            .withSchedule(new Schedule(true, "0 0 7 * * *", "Europe/Berlin"))
                            .withLanguage(MainLanguage.RU)
                            .withVersion(0L)
                            .build());
        }

        @Test
        void onboard_storesCriteriaAsVersionOne() {
            Onboarded onboarded = service().onboard(ONBOARDING);

            assertThat(onboarded.criteriaVersion()).isEqualTo(1);
            assertThat(criteria.findAll()).extracting(CriteriaVersion::version).containsExactly(1);
        }

        @Test
        void onboard_storesTheCountriesOfAHardRule() {
            service().onboard(withHardRule(COUNTRY_RULE));

            assertThat(criteria.findAll())
                    .singleElement()
                    .extracting(
                            version -> version.criteria().hardRules().getFirst().countries())
                    .isEqualTo(List.of("CH"));
        }

        @Test
        void onboard_createsTheCountryByTheUser() {
            service().onboard(ONBOARDING);

            assertThat(places.findAll()).singleElement().extracting(Place::name).isEqualTo("Switzerland");
        }

        @Test
        void onboard_worldwideSiteSearchesInTheCountry() {
            service().onboard(ONBOARDING);

            assertThat(sources.findById("linkedin").orElseThrow())
                    .extracting(SourceConfig::enabled, SourceConfig::keywords, SourceConfig::locations)
                    .containsExactly(
                            true,
                            List.of("java", "spring boot"),
                            List.of(new SourceLocation("Switzerland", switzerlandId())));
        }

        @Test
        void onboard_keepsTheCardCheckOfASource() {
            sources.save(sources.findById("linkedin").orElseThrow().withCardCheck(true));

            service().onboard(ONBOARDING);

            assertThat(sources.findById("linkedin").orElseThrow().cardCheck()).isTrue();
        }

        @Test
        void onboard_siteOfItsCountryNeedsNoLocationAndKeepsLimits() {
            service().onboard(ONBOARDING);

            assertThat(sources.findById("jobsch").orElseThrow())
                    .extracting(
                            SourceConfig::enabled,
                            SourceConfig::keywords,
                            SourceConfig::locations,
                            config -> config.limits().requestsPerDay())
                    .containsExactly(false, List.of("java", "spring boot"), List.of(), 300);
        }

        @Test
        void onboard_unknownZone_schedulesInZurich() {
            Onboarding unknownZone = new Onboarding(
                    "en",
                    "Mars/Olympus",
                    List.of("CH"),
                    List.of("java"),
                    List.of(),
                    List.of(),
                    CRITERIA,
                    List.of(),
                    false);

            Onboarded onboarded = service().onboard(unknownZone);

            assertThat(onboarded.settings().schedule()).isEqualTo(new Schedule(false, "0 0 7 * * *", "Europe/Zurich"));
        }

        @Test
        void onboard_unknownZoneInSpain_schedulesInMadrid() {
            Onboarded onboarded = service().onboard(in(List.of("ES"), "Mars/Olympus"));

            assertThat(onboarded.settings().schedule().zone()).isEqualTo("Europe/Madrid");
        }

        @Test
        void onboard_emptyZoneInCountryWithoutPreset_schedulesInUtc() {
            Onboarded onboarded = service().onboard(in(List.of("DE"), ""));

            assertThat(onboarded.settings().schedule().zone()).isEqualTo("UTC");
        }

        @Test
        void onboard_countryWithoutPreset_writesTheDefaultSuffixesAndWords() {
            Onboarded onboarded = service().onboard(in(List.of("DE"), "Europe/Berlin"));

            assertThat(onboarded.settings())
                    .extracting(Settings::companySuffixes, Settings::dedupWords)
                    .containsExactly(Settings.DEFAULT_COMPANY_SUFFIXES, DuplicateWords.defaults());
        }

        @Test
        void onboard_spain_writesItsSuffixesWithoutSwissOnes() {
            Onboarded onboarded = service().onboard(in(List.of("ES"), "Europe/Madrid"));

            assertThat(onboarded.settings().companySuffixes())
                    .containsExactly("S.L.", "S.L.U.", "S.A.", "SL", "SLU", "SA", "Ltd", "Inc");
        }

        @Test
        void onboard_switzerlandAndSpain_writesTheUnionOfSuffixes() {
            Onboarded onboarded = service().onboard(in(List.of("ES", "CH"), "Europe/Madrid"));

            assertThat(onboarded.settings().companySuffixes())
                    .containsExactly(
                            "AG", "SA", "GmbH", "Ltd", "Inc", "(Schweiz)", "S.L.", "S.L.U.", "S.A.", "SL", "SLU");
        }

        @Test
        void onboard_switzerlandAndSpain_addsTheSpanishWordsToTheDefaults() {
            Onboarded onboarded = service().onboard(in(List.of("CH", "ES"), "Europe/Zurich"));

            assertThat(onboarded.settings().dedupWords())
                    .extracting(DuplicateWords::levelWords, DuplicateWords::referenceLabels)
                    .containsExactly(
                            concat(DuplicateWords.DEFAULT_LEVEL_WORDS, "becario", "becaria", "practicas"),
                            concat(DuplicateWords.DEFAULT_REFERENCE_LABELS, "Referencia", "Código de oferta"));
        }

        @Test
        void onboard_siteOfAnotherCountrySwitchedOff_isAccepted() {
            service().onboard(in(List.of("ES"), "Europe/Madrid"));

            assertThat(sources.findById("jobsch").orElseThrow().enabled()).isFalse();
        }

        @Test
        void onboard_writesEveryOtherPartBeforeTheSettings() {
            List<String> seenOnSave = new ArrayList<>();

            serviceOver(new SeesStoredPartsOnSave(settings, seenOnSave)).onboard(ONBOARDING);

            assertThat(seenOnSave).containsExactly("places 1", "criteria 1", "linkedin enabled true");
        }

        @Test
        void status_noSettings_isNeededWithoutVacancies() {
            OnboardingStatus status = service().status();

            assertThat(status).isEqualTo(new OnboardingStatus(true, 0));
        }
    }

    @Nested
    class Configured {

        @BeforeEach
        void configure() {
            settings.save(SettingsFixture.create().build());
        }

        @Test
        void onboard_isRefusedWithoutWriting() {
            Throwable thrown = catchThrowable(() -> service().onboard(ONBOARDING));

            assertThat(thrown)
                    .isInstanceOf(IllegalTransitionException.class)
                    .hasMessage("Settings are configured already, for example in another tab");
            assertThat(criteria.findAll()).isEmpty();
            assertThat(places.findAll()).isEmpty();
        }

        @Test
        void status_isNotNeeded() {
            OnboardingStatus status = service().status();

            assertThat(status.needed()).isFalse();
        }
    }

    @Nested
    class BrokenOffBeforeSettings {

        @BeforeEach
        void breakOffOnce() {
            catchThrowable(() -> serviceOver(new FailsOnSave(settings)).onboard(ONBOARDING));
        }

        @Test
        void brokenOff_leavesTheStoreToBeOnboarded() {
            OnboardingStatus status = service().status();

            assertThat(status.needed()).isTrue();
        }

        @Test
        void onboard_repeated_writesNoSecondCriteriaVersionNorCountry() {
            Onboarded onboarded = service().onboard(ONBOARDING);

            assertThat(onboarded.criteriaVersion()).isEqualTo(1);
            assertThat(criteria.findAll()).hasSize(1);
            assertThat(places.findAll()).hasSize(1);
            assertThat(settings.find()).isPresent();
        }
    }

    @Nested
    class StoreWithVacanciesWithoutSettings {

        private Vacancy recent;
        private Vacancy older;

        @BeforeEach
        void storeEvaluated() {
            criteria.insert(CriteriaFixture.create().firstVersion(Instant.parse("2026-08-01T08:00:00Z")));
            recent = store(
                    vacancies,
                    VacancyFixture.create()
                            .withPostedAt(LocalDate.of(2026, 11, 1))
                            .passed(1));
            older = store(
                    vacancies,
                    VacancyFixture.create()
                            .withIdAndSource("a2")
                            .withPostedAt(LocalDate.of(2026, 8, 1))
                            .passed(1));
        }

        @Test
        void status_countsTheVacancies() {
            OnboardingStatus status = service().status();

            assertThat(status).isEqualTo(new OnboardingStatus(true, 2));
        }

        @Test
        void onboard_storesANewVersion() {
            Onboarded onboarded = service().onboard(ONBOARDING);

            assertThat(onboarded.criteriaVersion()).isEqualTo(2);
        }

        @Test
        void onboard_sendsBackThosePostedWithin60Days() {
            service().onboard(ONBOARDING);

            VacancyAssert.assertThat(vacancies.get(recent)).hasStatus(VacancyStatus.FETCHED);
            VacancyAssert.assertThat(vacancies.get(older)).hasStatus(VacancyStatus.PASSED);
        }
    }

    @Nested
    class InvalidPart {

        static Stream<Arguments> invalid() {
            return Stream.of(
                    Arguments.of(
                            "language",
                            with(
                                    "fr",
                                    List.of("CH"),
                                    List.of("java"),
                                    List.of("java"),
                                    CRITERIA,
                                    List.of(new SourceChoice("jobsch", true)))),
                    Arguments.of(
                            "countries",
                            with(
                                    "en",
                                    List.of("XX"),
                                    List.of("java"),
                                    List.of("java"),
                                    CRITERIA,
                                    List.of(new SourceChoice("jobsch", true)))),
                    Arguments.of(
                            "countries",
                            with(
                                    "en",
                                    List.of(),
                                    List.of("java"),
                                    List.of("java"),
                                    CRITERIA,
                                    List.of(new SourceChoice("linkedin", true)))),
                    Arguments.of(
                            "sources",
                            with(
                                    "en",
                                    List.of("ES"),
                                    List.of("java"),
                                    List.of("java"),
                                    CRITERIA,
                                    List.of(new SourceChoice("linkedin", true), new SourceChoice("jobsch", true)))),
                    Arguments.of(
                            "titleRules",
                            with(
                                    "en",
                                    List.of("CH"),
                                    List.of("java"),
                                    List.of("*"),
                                    CRITERIA,
                                    List.of(new SourceChoice("jobsch", true)))),
                    Arguments.of(
                            "criteria",
                            with(
                                    "en",
                                    List.of("CH"),
                                    List.of("java"),
                                    List.of("java"),
                                    new CriteriaDraft(
                                            List.of(), List.of(new RuleDraft(0, "Kotlin.", 1, null)), List.of(), ""),
                                    List.of(new SourceChoice("jobsch", true)))),
                    Arguments.of(
                            "sources",
                            with(
                                    "en",
                                    List.of("CH"),
                                    List.of("java"),
                                    List.of("java"),
                                    CRITERIA,
                                    List.of(new SourceChoice("stepstone", true)))),
                    Arguments.of(
                            "keywords",
                            with(
                                    "en",
                                    List.of("CH"),
                                    List.of("java", "Java"),
                                    List.of("java"),
                                    CRITERIA,
                                    List.of(new SourceChoice("jobsch", true)))));
        }

        private static Onboarding with(
                String language,
                List<String> countries,
                List<String> keywords,
                List<String> pass,
                CriteriaDraft criteria,
                List<SourceChoice> sources) {
            return new Onboarding(
                    language, "Europe/Zurich", countries, keywords, pass, List.of(), criteria, sources, false);
        }

        @ParameterizedTest
        @MethodSource("invalid")
        void onboard_namesThePart(String part, Onboarding onboarding) {
            OnboardingService service = service();

            assertThatThrownBy(() -> service.onboard(onboarding))
                    .isInstanceOf(InvalidPartException.class)
                    .extracting(e -> ((InvalidPartException) e).part())
                    .isEqualTo(part);
        }

        @ParameterizedTest
        @MethodSource("invalid")
        void onboard_writesNothing(String part, Onboarding onboarding) {
            catchThrowable(() -> service().onboard(onboarding));

            assertThat(criteria.findAll()).isEmpty();
            assertThat(places.findAll()).isEmpty();
            assertThat(settings.find()).isEmpty();
            assertThat(sources.findById("jobsch").orElseThrow().enabled()).isFalse();
        }
    }

    private static final class FailsOnSave extends ForwardingSettingsRepository {

        FailsOnSave(SettingsRepository delegate) {
            super(delegate);
        }

        @Override
        public Settings save(Settings settings) {
            throw new IllegalStateException("the store went away");
        }
    }

    private final class SeesStoredPartsOnSave extends ForwardingSettingsRepository {

        private final List<String> seen;

        SeesStoredPartsOnSave(SettingsRepository delegate, List<String> seen) {
            super(delegate);
            this.seen = seen;
        }

        @Override
        public Settings save(Settings settings) {
            seen.add("places " + places.findAll().size());
            seen.add("criteria " + criteria.findAll().size());
            seen.add("linkedin enabled "
                    + sources.findById("linkedin").orElseThrow().enabled());
            return super.save(settings);
        }
    }
}
