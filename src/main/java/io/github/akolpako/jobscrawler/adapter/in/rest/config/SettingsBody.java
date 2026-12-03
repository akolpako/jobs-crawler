package io.github.akolpako.jobscrawler.adapter.in.rest.config;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.Requests;
import io.github.akolpako.jobscrawler.domain.config.Settings;
import io.github.akolpako.jobscrawler.domain.duplicate.DuplicateWords;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * The settings, read and written as a whole. Fields are {@code @Nullable} because a request body may omit them;
 * {@link #toDomain} rejects a missing one, except those a client written before they existed does not send:
 * {@code dedupThreshold} then stays at {@link Settings#DEFAULT_DEDUP_THRESHOLD}, and {@code dedupLevelWords} and
 * {@code dedupReferenceLabels}, which the UI does not edit, keep the stored lists. A response always has every field.
 *
 * @param dedupThreshold       from above 0 to 1: the containment of texts from which postings make a strong pair
 * @param dedupLevelWords      words of a title that say its level; two titles with different ones are two vacancies
 * @param dedupReferenceLabels what a text writes before the employer's number of the vacancy
 * @param version              the version read; a save with an older one is refused with 409
 */
record SettingsBody(
        @Nullable TitleRulesBody titleRules,
        @Nullable List<String> companySuffixes,
        @Nullable Integer reevaluateDays,
        @Nullable Double dedupThreshold,
        @Nullable List<String> dedupLevelWords,
        @Nullable List<String> dedupReferenceLabels,
        @Nullable ScheduleBody schedule,
        @Nullable Long version) {

    static SettingsBody from(Settings settings) {
        return new SettingsBody(
                TitleRulesBody.from(settings.titleRules()),
                settings.companySuffixes(),
                settings.reevaluateDays(),
                settings.dedupThreshold(),
                settings.dedupWords().levelWords(),
                settings.dedupWords().referenceLabels(),
                ScheduleBody.from(settings.schedule()),
                settings.version());
    }

    /** @param stored the words of the stored settings, kept for a list the body omits */
    Settings toDomain(DuplicateWords stored) {
        TitleRulesBody rules = Requests.required(titleRules, "titleRules");
        List<String> suffixes = Requests.required(companySuffixes, "companySuffixes");
        int days = Requests.required(reevaluateDays, "reevaluateDays");
        Double threshold = dedupThreshold;
        List<String> levelWords = dedupLevelWords;
        List<String> referenceLabels = dedupReferenceLabels;
        ScheduleBody when = Requests.required(schedule, "schedule");
        long read = Requests.required(version, "version");
        return Requests.build(
                "settings",
                () -> new Settings(
                        rules.toDomain(),
                        suffixes,
                        days,
                        threshold == null ? Settings.DEFAULT_DEDUP_THRESHOLD : threshold,
                        new DuplicateWords(
                                levelWords == null ? stored.levelWords() : levelWords,
                                referenceLabels == null ? stored.referenceLabels() : referenceLabels),
                        when.toDomain(),
                        read));
    }
}
