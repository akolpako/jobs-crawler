package io.github.akolpako.jobscrawler.adapter.in.rest.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ProblemAssert;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.RestSliceTest;
import io.github.akolpako.jobscrawler.adapter.in.scheduler.ServerSchedule;
import io.github.akolpako.jobscrawler.application.port.in.config.ConfigureUseCase;
import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.application.port.out.shared.StoreRefusal;
import io.github.akolpako.jobscrawler.domain.config.Schedule;
import io.github.akolpako.jobscrawler.domain.config.Settings;
import io.github.akolpako.jobscrawler.domain.config.TitleRules;
import io.github.akolpako.jobscrawler.domain.duplicate.DuplicateWords;
import io.github.akolpako.jobscrawler.domain.fixture.SettingsFixture;
import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

@RestSliceTest
class SettingsControllerTest {

    private static final String SETTINGS_JSON = """
            {"titleRules": {"pass": ["java", "entwickler"], "fail": ["junior", "praktik*"], "overrides": ["java"]},
             "companySuffixes": ["AG", "(Schweiz)"], "reevaluateDays": 30, "dedupThreshold": 0.9,
             "dedupLevelWords": ["junior", "senior"], "dedupReferenceLabels": ["Job ID"],
             "schedule": {"enabled": true, "cron": "0 0 7 * * *", "zone": "Europe/Zurich"},
             "scheduleRuns": false, "language": "ru", "version": 4}""";
    private static final Settings SETTINGS = SettingsFixture.create()
            .withTitleRules(
                    new TitleRules(List.of("java", "entwickler"), List.of("junior", "praktik*"), List.of("java")))
            .withCompanySuffixes("AG", "(Schweiz)")
            .withReevaluateDays(30)
            .withDedupWords(new DuplicateWords(List.of("junior", "senior"), List.of("Job ID")))
            .withSchedule(new Schedule(true, "0 0 7 * * *", "Europe/Zurich"))
            .withLanguage(MainLanguage.RU)
            .withVersion(4L)
            .build();
    private static final String SCHEDULE =
            "\"schedule\": {\"enabled\": true, \"cron\": \"0 0 7 * * *\", \"zone\": \"Europe/Zurich\"}";
    private static final String SCHEDULE_AND_VERSION = SCHEDULE + ", \"version\": 4";

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private ConfigureUseCase configure;

    @Autowired
    private ServerSchedule serverSchedule;

    @Test
    void get_configured_returnsTitleRules() {
        given(configure.settings()).willReturn(Optional.of(SETTINGS));

        assertThat(mvc.get().uri("/api/settings")).hasStatusOk().bodyJson().isStrictlyEqualTo(SETTINGS_JSON);
    }

    @Test
    void get_serverRunsTheSchedule_saysSo() {
        given(configure.settings()).willReturn(Optional.of(SETTINGS));
        given(serverSchedule.runs()).willReturn(true);

        assertThat(mvc.get().uri("/api/settings"))
                .hasStatusOk()
                .bodyJson()
                .isStrictlyEqualTo(SETTINGS_JSON.replace("\"scheduleRuns\": false", "\"scheduleRuns\": true"));
    }

    @Test
    void get_notConfigured_returnsNotFound() {
        given(configure.settings()).willReturn(Optional.empty());

        ProblemAssert.assertThat(mvc.get().uri("/api/settings"))
                .isProblem(HttpStatus.NOT_FOUND, "Settings are not configured yet");
    }

    @Test
    void put_validSettings_savesThem() {
        mvc.put()
                .uri("/api/settings")
                .contentType(MediaType.APPLICATION_JSON)
                .content(SETTINGS_JSON)
                .exchange();

        verify(configure).saveSettings(SETTINGS);
    }

    @Test
    void put_bodyAsReadFromAServerThatRunsTheSchedule_savesTheSettings() {
        mvc.put()
                .uri("/api/settings")
                .contentType(MediaType.APPLICATION_JSON)
                .content(SETTINGS_JSON.replace("\"scheduleRuns\": false", "\"scheduleRuns\": true"))
                .exchange();

        verify(configure).saveSettings(SETTINGS);
    }

    @Test
    void put_validSettings_returnsThemWithNewVersion() {
        given(configure.saveSettings(SETTINGS)).willReturn(SETTINGS.withVersion(5L));

        assertThat(mvc.put()
                        .uri("/api/settings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(SETTINGS_JSON))
                .hasStatusOk()
                .bodyJson()
                .isStrictlyEqualTo(SETTINGS_JSON.replace("\"version\": 4", "\"version\": 5"));
    }

    @Test
    void put_reasonsWithoutOther_savesThemWithOther() {
        mvc.put()
                .uri("/api/settings")
                .contentType(MediaType.APPLICATION_JSON)
                .content(SETTINGS_JSON.replace(", {\"key\": \"other\", \"label\": \"Other\"}", ""))
                .exchange();

        verify(configure).saveSettings(SETTINGS);
    }

    @Test
    void put_staleVersion_returnsConflict() {
        given(configure.saveSettings(SETTINGS))
                .willThrow(new ConcurrentUpdateException(StoreRefusal.SETTINGS_CHANGED.with()));

        ProblemAssert.assertThat(mvc.put()
                        .uri("/api/settings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(SETTINGS_JSON))
                .isProblem(HttpStatus.CONFLICT, "Settings changed since it was read, or is gone");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            "rejectReasons": [] | version is required
            """)
    void put_noVersion_returnsBadRequest(String fields, String detail) {
        ProblemAssert.assertThat(mvc.put()
                        .uri("/api/settings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                "{\"titleRules\": {\"pass\": [], \"fail\": [], \"overrides\": []}, \"companySuffixes\": [], "
                                        + "\"reevaluateDays\": 30, " + SCHEDULE + ", " + fields + "}"))
                .isProblem(HttpStatus.BAD_REQUEST, detail);
    }

    @Test
    void put_withoutDedupThreshold_savesTheDefault() {
        mvc.put()
                .uri("/api/settings")
                .contentType(MediaType.APPLICATION_JSON)
                .content(SETTINGS_JSON.replace(" \"dedupThreshold\": 0.9,", ""))
                .exchange();

        verify(configure).saveSettings(SETTINGS);
    }

    @Test
    void put_withoutDedupWords_keepsTheStoredOnes() {
        given(configure.settings()).willReturn(Optional.of(SETTINGS));

        mvc.put()
                .uri("/api/settings")
                .contentType(MediaType.APPLICATION_JSON)
                .content(SETTINGS_JSON.replace(
                        "\"dedupLevelWords\": [\"junior\", \"senior\"], \"dedupReferenceLabels\": [\"Job ID\"],", ""))
                .exchange();

        verify(configure).saveSettings(SETTINGS);
    }

    @Test
    void put_withDedupWords_savesThem() {
        given(configure.settings()).willReturn(Optional.of(SETTINGS));

        mvc.put()
                .uri("/api/settings")
                .contentType(MediaType.APPLICATION_JSON)
                .content(SETTINGS_JSON.replace(
                        "\"dedupReferenceLabels\": [\"Job ID\"]", "\"dedupReferenceLabels\": [\"Req ID\"]"))
                .exchange();

        verify(configure)
                .saveSettings(SettingsFixture.create()
                        .withTitleRules(SETTINGS.titleRules())
                        .withCompanySuffixes("AG", "(Schweiz)")
                        .withReevaluateDays(30)
                        .withDedupWords(new DuplicateWords(List.of("junior", "senior"), List.of("Req ID")))
                        .withSchedule(SETTINGS.schedule())
                        .withLanguage(MainLanguage.RU)
                        .withVersion(4L)
                        .build());
    }

    @Test
    void put_withoutLanguage_keepsTheStoredOne() {
        given(configure.settings()).willReturn(Optional.of(SETTINGS));

        mvc.put()
                .uri("/api/settings")
                .contentType(MediaType.APPLICATION_JSON)
                .content(SETTINGS_JSON.replace(" \"language\": \"ru\",", ""))
                .exchange();

        verify(configure).saveSettings(SETTINGS);
    }

    @Test
    void put_withoutLanguageAndNothingStored_savesEnglish() {
        given(configure.settings()).willReturn(Optional.empty());

        mvc.put()
                .uri("/api/settings")
                .contentType(MediaType.APPLICATION_JSON)
                .content(SETTINGS_JSON.replace(" \"language\": \"ru\",", ""))
                .exchange();

        verify(configure)
                .saveSettings(SettingsFixture.create()
                        .withTitleRules(SETTINGS.titleRules())
                        .withCompanySuffixes("AG", "(Schweiz)")
                        .withReevaluateDays(30)
                        .withDedupWords(SETTINGS.dedupWords())
                        .withSchedule(SETTINGS.schedule())
                        .withVersion(4L)
                        .build());
    }

    @Test
    void put_unknownLanguage_returnsBadRequest() {
        ProblemAssert.assertThat(mvc.put()
                        .uri("/api/settings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(SETTINGS_JSON.replace("\"language\": \"ru\"", "\"language\": \"fr\"")))
                .isProblem(HttpStatus.BAD_REQUEST, "Unknown language 'fr', use one of: en, ru, de");
    }

    @Test
    void put_blankLevelWord_returnsBadRequest() {
        ProblemAssert.assertThat(mvc.put()
                        .uri("/api/settings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(SETTINGS_JSON.replace("[\"junior\", \"senior\"]", "[\"junior\", \" \"]")))
                .isProblem(HttpStatus.BAD_REQUEST, "Invalid settings: dedupLevelWords must not have blank entries");
    }

    @Test
    void put_dedupThresholdAboveOne_returnsBadRequest() {
        ProblemAssert.assertThat(mvc.put()
                        .uri("/api/settings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(SETTINGS_JSON.replace("\"dedupThreshold\": 0.9", "\"dedupThreshold\": 1.5")))
                .isProblem(HttpStatus.BAD_REQUEST, "Invalid settings: dedupThreshold must be above 0 and at most 1");
    }

    @Test
    void put_invalidWord_returnsBadRequest() {
        ProblemAssert.assertThat(mvc.put()
                        .uri("/api/settings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                {"titleRules": {"pass": ["ja*va"], "fail": [], "overrides": []}, "companySuffixes": [], "reevaluateDays": 30, "version": 4,
                 "schedule": {"enabled": true, "cron": "0 0 7 * * *", "zone": "Europe/Zurich"}}"""))
                .isProblem(
                        HttpStatus.BAD_REQUEST,
                        "Invalid settings: Invalid word in pass: 'ja*va'. Words must not be blank; '*' is allowed only at the end.");
    }

    @Test
    void put_missingList_returnsBadRequest() {
        ProblemAssert.assertThat(mvc.put()
                        .uri("/api/settings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                {"titleRules": {"pass": ["java"], "fail": []}, "companySuffixes": [], "reevaluateDays": 30, "version": 4,
                 "schedule": {"enabled": true, "cron": "0 0 7 * * *", "zone": "Europe/Zurich"}}"""))
                .isProblem(HttpStatus.BAD_REQUEST, "titleRules.overrides is required");
    }

    @Test
    void put_nullWord_returnsBadRequest() {
        ProblemAssert.assertThat(mvc.put()
                        .uri("/api/settings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                {"titleRules": {"pass": [null], "fail": [], "overrides": []}, "companySuffixes": [], "reevaluateDays": 30, "version": 4,
                 "schedule": {"enabled": true, "cron": "0 0 7 * * *", "zone": "Europe/Zurich"}}"""))
                .isProblem(HttpStatus.BAD_REQUEST, "Invalid settings: a value is missing");
    }

    @Test
    void put_invalidSettings_savesNothing() {
        mvc.put()
                .uri("/api/settings")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                {"titleRules": {"pass": [" "], "fail": [], "overrides": []}, "companySuffixes": [], "reevaluateDays": 30, "version": 4,
                 "schedule": {"enabled": true, "cron": "0 0 7 * * *", "zone": "Europe/Zurich"}}""")
                .exchange();

        verify(configure, never()).saveSettings(any());
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            {"enabled": true, "cron": "0 0 7 * *", "zone": "Europe/Zurich"}  | Invalid settings: schedule.cron '0 0 7 * *' is not a cron expression of six fields, seconds first, such as '0 0 7 * * *'
            {"enabled": true, "cron": "0 0 7 * * *", "zone": "Bern/Mars"}    | Invalid settings: Unknown time zone 'Bern/Mars'
            {"enabled": true, "zone": "Europe/Zurich"}                       | schedule.cron is required
            {"cron": "0 0 7 * * *", "zone": "Europe/Zurich"}                 | schedule.enabled is required
            {"enabled": true, "cron": "0 0 7 * * *"}                         | schedule.zone is required
            """)
    void put_badSchedule_returnsBadRequest(String schedule, String detail) {
        ProblemAssert.assertThat(mvc.put()
                        .uri("/api/settings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                "{\"titleRules\": {\"pass\": [], \"fail\": [], \"overrides\": []}, \"companySuffixes\": [], "
                                        + "\"reevaluateDays\": 30, \"schedule\": " + schedule
                                        + ", \"version\": 4}"))
                .isProblem(HttpStatus.BAD_REQUEST, detail);
    }

    @Test
    void put_noSchedule_returnsBadRequest() {
        ProblemAssert.assertThat(mvc.put()
                        .uri("/api/settings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(SETTINGS_JSON.replaceAll("\\s*\"schedule\": \\{[^}]*},", "")))
                .isProblem(HttpStatus.BAD_REQUEST, "schedule is required");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            "reevaluateDays": 30                         | companySuffixes is required
            "companySuffixes": ["AG"]                    | reevaluateDays is required
            "companySuffixes": ["AG"], "reevaluateDays": 0 | Invalid settings: reevaluateDays must be at least 1
            "companySuffixes": ["()"], "reevaluateDays": 30 | Invalid settings: Invalid company suffix: '()'
            """)
    void put_badSuffixesOrReevaluation_returnsBadRequest(String fields, String detail) {
        ProblemAssert.assertThat(mvc.put()
                        .uri("/api/settings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"titleRules\": {\"pass\": [], \"fail\": [], \"overrides\": []}, " + fields + ", "
                                + SCHEDULE_AND_VERSION + "}"))
                .isProblem(HttpStatus.BAD_REQUEST, detail);
    }
}
