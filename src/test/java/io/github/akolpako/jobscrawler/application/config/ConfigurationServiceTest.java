package io.github.akolpako.jobscrawler.application.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.Assertions.tuple;

import io.github.akolpako.jobscrawler.application.collect.SourceAdapters;
import io.github.akolpako.jobscrawler.application.collect.SourceUsage;
import io.github.akolpako.jobscrawler.application.fake.FakeLimitResets;
import io.github.akolpako.jobscrawler.application.fake.FakePlaceRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeRequestBudget;
import io.github.akolpako.jobscrawler.application.fake.FakeRunRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeSettingsRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeSourceConfigRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeVacancyRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeVacancySource;
import io.github.akolpako.jobscrawler.application.fake.MutableClock;
import io.github.akolpako.jobscrawler.application.fake.StoredVacancies;
import io.github.akolpako.jobscrawler.application.port.in.config.SourceOverview;
import io.github.akolpako.jobscrawler.application.port.in.config.SourceWithoutAdapterException;
import io.github.akolpako.jobscrawler.application.port.in.config.UnknownSourceException;
import io.github.akolpako.jobscrawler.application.port.out.collect.SourceBadge;
import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.application.shared.PipelineClock;
import io.github.akolpako.jobscrawler.domain.config.Settings;
import io.github.akolpako.jobscrawler.domain.config.SourceConfig;
import io.github.akolpako.jobscrawler.domain.config.SourceLocation;
import io.github.akolpako.jobscrawler.domain.config.TitleRules;
import io.github.akolpako.jobscrawler.domain.fixture.PlaceFixture;
import io.github.akolpako.jobscrawler.domain.fixture.RunFixture;
import io.github.akolpako.jobscrawler.domain.fixture.SettingsFixture;
import io.github.akolpako.jobscrawler.domain.fixture.SourceConfigFixture;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyFixture;
import io.github.akolpako.jobscrawler.domain.place.Place;
import io.github.akolpako.jobscrawler.domain.run.NextRun;
import io.github.akolpako.jobscrawler.domain.run.RunRefusal;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class ConfigurationServiceTest {

    private static final Instant HALF_PAST_MIDNIGHT_16_NOV_ZURICH = Instant.parse("2026-11-15T23:30:00Z");
    private static final String TERMS = "https://www.example.com/terms";
    private static final LocalDate TODAY_IN_ZURICH = LocalDate.of(2026, 11, 16);

    private final FakeSettingsRepository settings = new FakeSettingsRepository();
    private final FakeSourceConfigRepository sources = new FakeSourceConfigRepository();
    private final FakeRunRepository runs = new FakeRunRepository();
    private final FakeRequestBudget budget = new FakeRequestBudget();
    private final FakePlaceRepository places = new FakePlaceRepository();
    private final FakeVacancyRepository vacancies = new FakeVacancyRepository();
    private final ConfigurationService service = configurationService();

    private ConfigurationService configurationService() {
        return configurationService(new FakeVacancySource("jobsch"));
    }

    private ConfigurationService configurationService(FakeVacancySource adapter) {
        MutableClock clock = new MutableClock(HALF_PAST_MIDNIGHT_16_NOV_ZURICH);
        return new ConfigurationService(
                settings,
                sources,
                new SourceAdapters(List.of(adapter)),
                new SourceUsage(runs, budget, new FakeLimitResets(), new PipelineClock(settings, clock), vacancies),
                places);
    }

    @Test
    void mainLanguage_noSettings_isEnglish() {
        assertThat(service.mainLanguage()).isEqualTo(MainLanguage.EN);
    }

    @Test
    void mainLanguage_savedByAnotherInstance_isReadAtOnce() {
        Settings stored = settings.save(SettingsFixture.create().build());
        configurationService()
                .saveSettings(SettingsFixture.create()
                        .withLanguage(MainLanguage.RU)
                        .build()
                        .withVersion(stored.version()));

        assertThat(service.mainLanguage()).isEqualTo(MainLanguage.RU);
    }

    @Test
    void sources_vacanciesWaitForText_countsThoseOfEachSource() {
        sources.save(SourceConfigFixture.create().withId("jobsch").build());
        sources.save(SourceConfigFixture.create().withId("linkedin").build());
        StoredVacancies.store(vacancies, VacancyFixture.create());
        StoredVacancies.store(vacancies, VacancyFixture.create().fetched());

        assertThat(service.sources())
                .extracting(overview -> overview.config().id(), SourceOverview::textsWaiting)
                .containsExactly(tuple("jobsch", 1L), tuple("linkedin", 0L));
    }

    @Test
    void saveSettings_currentVersion_replacesStoredOnes() {
        Settings stored = settings.save(SettingsFixture.create()
                .withTitleRules(new TitleRules(List.of("java"), List.of(), List.of()))
                .build());
        Settings changed = SettingsFixture.create()
                .withTitleRules(new TitleRules(List.of("java", "entwickler"), List.of("junior"), List.of()))
                .build()
                .withVersion(stored.version());

        Settings saved = service.saveSettings(changed);

        assertThat(service.settings()).contains(saved).contains(changed.withVersion(1L));
    }

    @Test
    void saveSettings_staleVersion_isRefused() {
        Settings read = settings.save(SettingsFixture.create().build());
        settings.save(SettingsFixture.create().withReevaluateDays(30).build().withVersion(read.version()));

        assertThatThrownBy(() ->
                        service.saveSettings(SettingsFixture.create().build().withVersion(read.version())))
                .isInstanceOf(ConcurrentUpdateException.class);
        assertThat(service.settings())
                .get()
                .extracting(Settings::reevaluateDays)
                .isEqualTo(30);
    }

    @Test
    void saveSettings_noVersion_isRefused() {
        settings.save(SettingsFixture.create().build());

        assertThatThrownBy(() -> service.saveSettings(
                        SettingsFixture.create().withReevaluateDays(30).build()))
                .isInstanceOf(ConcurrentUpdateException.class);
    }

    @Test
    void saveSource_currentVersion_replacesConfig() {
        SourceConfig stored = sources.save(SourceConfigFixture.create()
                .withId("jobsch")
                .withKeywords("java")
                .build());
        SourceConfig changed = SourceConfigFixture.create()
                .withId("jobsch")
                .withKeywords("kotlin")
                .disabled()
                .build()
                .withVersion(stored.version());

        service.saveSource(changed);

        assertThat(sources.findAll()).containsExactly(changed.withVersion(1L));
    }

    @Test
    void locationAt_storedPlace_isNamedAfterIt() {
        Place switzerland = places.insert(PlaceFixture.country().unsaved().build());

        SourceLocation location = service.locationAt(switzerland.id());

        assertThat(location).isEqualTo(new SourceLocation("Switzerland", switzerland.id()));
    }

    @Test
    void locationAt_unknownPlace_isRefused() {
        assertThatThrownBy(() -> service.locationAt("place-unknown"))
                .isInstanceOf(InvalidValueException.class)
                .hasMessage("No place place-unknown");
    }

    @Test
    void saveSource_locationOfAStoredPlace_isStoredWithIt() {
        Place switzerland = places.insert(PlaceFixture.country().unsaved().build());
        SourceConfig stored =
                sources.save(SourceConfigFixture.create().withId("jobsch").build());
        SourceConfig linked = SourceConfigFixture.create()
                .withId("jobsch")
                .withLocations(new SourceLocation("Switzerland", switzerland.id()))
                .build()
                .withVersion(stored.version());

        service.saveSource(linked);

        assertThat(sources.findAll()).containsExactly(linked.withVersion(1L));
    }

    @Test
    void saveSource_newLocationOfAnUnknownPlace_isRefused() {
        SourceConfig stored =
                sources.save(SourceConfigFixture.create().withId("jobsch").build());

        assertThatThrownBy(() -> service.saveSource(SourceConfigFixture.create()
                        .withId("jobsch")
                        .withLocations(new SourceLocation("Bern", "place-gone"))
                        .build()
                        .withVersion(stored.version())))
                .isInstanceOf(InvalidValueException.class)
                .hasMessage("No place place-gone");
    }

    @Test
    void saveSource_locationLinkedBeforeToAPlaceNowGone_isKept() {
        SourceConfig stored = sources.save(SourceConfigFixture.create()
                .withId("jobsch")
                .withLocations(new SourceLocation("Bern", "place-gone"))
                .build());
        SourceConfig changed = SourceConfigFixture.create()
                .withId("jobsch")
                .withKeywords("kotlin")
                .withLocations(new SourceLocation("Bern", "place-gone"))
                .build()
                .withVersion(stored.version());

        service.saveSource(changed);

        assertThat(sources.findAll()).containsExactly(changed.withVersion(1L));
    }

    @Test
    void saveSource_newLocationTheSiteRefuses_isRefusedWithItsReason() {
        ConfigurationService refusing =
                configurationService(new FakeVacancySource("jobsch").withRefusedLocations("Atlantis"));
        SourceConfig stored =
                sources.save(SourceConfigFixture.create().withId("jobsch").build());

        assertThatThrownBy(() -> refusing.saveSource(SourceConfigFixture.create()
                        .withId("jobsch")
                        .withLocations("Bern", "Atlantis")
                        .build()
                        .withVersion(stored.version())))
                .isInstanceOf(InvalidValueException.class)
                .hasMessage(FakeVacancySource.refusal("Atlantis").in(MainLanguage.EN));
    }

    @Test
    void saveSource_newLocationTheSiteRefuses_keepsTheStoredConfig() {
        ConfigurationService refusing =
                configurationService(new FakeVacancySource("jobsch").withRefusedLocations("Atlantis"));
        SourceConfig stored =
                sources.save(SourceConfigFixture.create().withId("jobsch").build());

        catchThrowable(() -> refusing.saveSource(SourceConfigFixture.create()
                .withId("jobsch")
                .withLocations("Atlantis")
                .build()
                .withVersion(stored.version())));

        assertThat(sources.findAll()).containsExactly(stored);
    }

    @Test
    void saveSource_refusedLocationSavedBefore_isKept() {
        ConfigurationService refusing =
                configurationService(new FakeVacancySource("jobsch").withRefusedLocations("Atlantis"));
        SourceConfig stored = sources.save(SourceConfigFixture.create()
                .withId("jobsch")
                .withLocations("Atlantis")
                .build());
        SourceConfig changed = SourceConfigFixture.create()
                .withId("jobsch")
                .withKeywords("kotlin")
                .withLocations("Atlantis")
                .build()
                .withVersion(stored.version());

        refusing.saveSource(changed);

        assertThat(sources.findAll()).containsExactly(changed.withVersion(1L));
    }

    @Test
    void saveSource_staleVersion_isRefused() {
        SourceConfig read =
                sources.save(SourceConfigFixture.create().withId("jobsch").build());
        sources.save(
                SourceConfigFixture.create().withId("jobsch").disabled().build().withVersion(read.version()));

        assertThatThrownBy(() -> service.saveSource(
                        SourceConfigFixture.create().withId("jobsch").build().withVersion(read.version())))
                .isInstanceOf(ConcurrentUpdateException.class);
    }

    @Test
    void saveSource_unknownSource_throws() {
        sources.save(SourceConfigFixture.create().withId("jobsch").build());
        SourceConfig unknown =
                SourceConfigFixture.create().withId("indeed").build().withVersion(0L);

        assertThatThrownBy(() -> service.saveSource(unknown))
                .isInstanceOf(UnknownSourceException.class)
                .hasMessage("Unknown source 'indeed'");
    }

    @Test
    void saveSource_unknownSource_addsNoConfig() {
        sources.save(SourceConfigFixture.create().withId("jobsch").build());

        catchThrowable(() -> service.saveSource(
                SourceConfigFixture.create().withId("indeed").build().withVersion(0L)));

        assertThat(sources.findAll()).extracting(SourceConfig::id).containsExactly("jobsch");
    }

    @Test
    void saveSource_sourceWithoutAdapter_isRefused() {
        SourceConfig stored = sources.save(
                SourceConfigFixture.create().withId("linkedin").disabled().build());

        assertThatThrownBy(() -> service.saveSource(
                        SourceConfigFixture.create().withId("linkedin").build().withVersion(stored.version())))
                .isInstanceOf(SourceWithoutAdapterException.class);
        assertThat(sources.findById("linkedin")).contains(stored);
    }

    @Test
    void addMissingSources_adapterWithoutConfig_storesItsDefaultSwitchedOff() {
        List<String> added = service.addMissingSources();

        assertThat(added).containsExactly("jobsch");
        assertThat(sources.findById("jobsch"))
                .get()
                .extracting(SourceConfig::enabled, SourceConfig::keywords, SourceConfig::version)
                .containsExactly(false, List.of(), 0L);
    }

    @Test
    void addMissingSources_configStored_keepsIt() {
        SourceConfig stored = sources.save(SourceConfigFixture.create()
                .withId("jobsch")
                .withKeywords("kotlin")
                .build());

        List<String> added = service.addMissingSources();

        assertThat(added).isEmpty();
        assertThat(sources.findAll()).containsExactly(stored);
    }

    @Test
    void addMissingSources_configWithoutAdapter_isLeftAlone() {
        SourceConfig linkedin =
                sources.save(SourceConfigFixture.create().withId("linkedin").build());

        service.addMissingSources();

        assertThat(sources.findAll()).extracting(SourceConfig::id).containsExactly("jobsch", "linkedin");
        assertThat(sources.findById("linkedin")).contains(linkedin);
    }

    @Test
    void addMissingSources_secondInstance_addsNothingMore() {
        ConfigurationService other = configurationService();
        other.addMissingSources();

        assertThat(service.addMissingSources()).isEmpty();
    }

    @Test
    void sources_sourceWithAdapter_hasItsBadge() {
        sources.save(SourceConfigFixture.create().withId("jobsch").build());

        assertThat(service.sources())
                .singleElement()
                .extracting(SourceOverview::badge)
                .isEqualTo(new SourceBadge("jobsch site", "J", "#123456"));
    }

    @Test
    void sources_sourceWithoutAdapter_hasNoBadge() {
        sources.save(SourceConfigFixture.create().withId("linkedin").build());

        assertThat(service.sources())
                .singleElement()
                .extracting(SourceOverview::badge)
                .isNull();
    }

    @Test
    void sources_adapterDeclaringTerms_hasTheirPage() {
        sources.save(SourceConfigFixture.create().withId("jobsch").build());

        assertThat(configurationService(new FakeVacancySource("jobsch").withTermsUrl(TERMS))
                        .sources())
                .singleElement()
                .extracting(SourceOverview::termsUrl)
                .isEqualTo(URI.create(TERMS));
    }

    @Test
    void sources_adapterDeclaringNoTerms_hasNoTermsPage() {
        sources.save(SourceConfigFixture.create().withId("jobsch").build());

        assertThat(service.sources())
                .singleElement()
                .extracting(SourceOverview::termsUrl)
                .isNull();
    }

    @Test
    void sources_requestsReservedToday_countsTodayInZurich() {
        settings.save(SettingsFixture.create().build());
        sources.save(SourceConfigFixture.create().withId("jobsch").build());
        budget.reserve("jobsch", TODAY_IN_ZURICH.minusDays(1), 30, 400);
        budget.reserve("jobsch", TODAY_IN_ZURICH, 20, 400);

        assertThat(service.sources())
                .singleElement()
                .extracting(SourceOverview::requestsToday)
                .isEqualTo(20);
    }

    @Test
    void sources_lastRunWithinInterval_hasNextRunTime() {
        sources.save(SourceConfigFixture.create()
                .withId("jobsch")
                .withMinIntervalMinutes(60)
                .build());
        Instant lastStart = HALF_PAST_MIDNIGHT_16_NOV_ZURICH.minus(Duration.ofMinutes(20));
        runs.insert(RunFixture.collect().startedAt(lastStart).build());

        assertThat(service.sources())
                .singleElement()
                .extracting(SourceOverview::nextRun)
                .isEqualTo(new NextRun.Interval(
                        lastStart.plus(Duration.ofMinutes(60)).minus(NextRun.SLACK)));
    }

    @Test
    void sources_lastRunLongAgo_mayRunNow() {
        sources.save(SourceConfigFixture.create()
                .withId("jobsch")
                .withMinIntervalMinutes(60)
                .build());
        runs.insert(RunFixture.collect()
                .withoutLaunch()
                .startedAt(HALF_PAST_MIDNIGHT_16_NOV_ZURICH.minus(Duration.ofHours(2)))
                .build());

        assertThat(service.sources())
                .singleElement()
                .extracting(SourceOverview::nextRun)
                .isNull();
    }

    @Test
    void sources_lastAttemptBlocked_isCoolingDownWithTheBlocksInARow() {
        sources.save(SourceConfigFixture.create()
                .withId("jobsch")
                .withMinIntervalMinutes(60)
                .build());
        Instant blockedAt = HALF_PAST_MIDNIGHT_16_NOV_ZURICH.minus(Duration.ofHours(2));
        runs.insert(RunFixture.collect()
                .withRequests(1)
                .blockedBy(new RunRefusal(1, 2, List.of(), 2))
                .startedAt(blockedAt.minusSeconds(60))
                .succeededAt(blockedAt)
                .build());

        assertThat(service.sources())
                .singleElement()
                .extracting(SourceOverview::nextRun)
                .isEqualTo(
                        new NextRun.Blocked(blockedAt.plus(Duration.ofHours(6)).minus(NextRun.SLACK), 1, 2));
    }
}
