package io.github.akolpako.jobscrawler.adapter.in.rest.config;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.domain.config.Settings;
import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import java.util.List;
import java.util.Objects;

/**
 * The settings, read as a whole; {@link SettingsRequest} writes them.
 *
 * @param dedupThreshold       from above 0 to 1: the containment of texts from which postings make a strong pair
 * @param dedupLevelWords      words of a title that say its level; two titles with different ones are two vacancies
 * @param dedupReferenceLabels what a text writes before the employer's number of the vacancy
 * @param scheduleRuns         whether this server starts collections on its own; no setting, so a save ignores it
 * @param language             the main language
 * @param version              the version to send back with a save
 */
public record SettingsBody(
        TitleRulesBody titleRules,
        List<String> companySuffixes,
        int reevaluateDays,
        double dedupThreshold,
        List<String> dedupLevelWords,
        List<String> dedupReferenceLabels,
        ScheduleBody schedule,
        boolean scheduleRuns,
        @KeysOf(MainLanguage.class) String language,
        long version) {

    public static SettingsBody from(Settings settings, boolean scheduleRuns) {
        return new SettingsBody(
                TitleRulesBody.from(settings.titleRules()),
                settings.companySuffixes(),
                settings.reevaluateDays(),
                settings.dedupThreshold(),
                settings.dedupWords().levelWords(),
                settings.dedupWords().referenceLabels(),
                ScheduleBody.from(settings.schedule()),
                scheduleRuns,
                settings.language().key(),
                Objects.requireNonNull(settings.version(), "stored settings have no version"));
    }
}
