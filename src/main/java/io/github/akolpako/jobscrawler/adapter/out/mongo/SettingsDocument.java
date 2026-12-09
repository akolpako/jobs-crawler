package io.github.akolpako.jobscrawler.adapter.out.mongo;

import io.github.akolpako.jobscrawler.domain.config.Schedule;
import io.github.akolpako.jobscrawler.domain.config.Settings;
import io.github.akolpako.jobscrawler.domain.config.TitleRules;
import io.github.akolpako.jobscrawler.domain.duplicate.DuplicateWords;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * The defaults of the settings live here only: they fill fields that documents and presets written before the field
 * existed do not have. Older documents may have a list {@code rejectReasons}; it is not read (reject
 * reasons come from the criteria) and disappears with the next save.
 *
 * @param companySuffixes {@code null} in older documents, read as {@link Settings#DEFAULT_COMPANY_SUFFIXES}
 * @param reevaluateDays  {@code null} in older documents, read as {@link Settings#DEFAULT_REEVALUATE_DAYS}
 * @param dedupThreshold  {@code null} in older documents, read as {@link Settings#DEFAULT_DEDUP_THRESHOLD}
 * @param dedupLevelWords {@code null} in older documents, read as {@link DuplicateWords#DEFAULT_LEVEL_WORDS}
 * @param dedupReferenceLabels {@code null} in older documents, read as
 *                        {@link DuplicateWords#DEFAULT_REFERENCE_LABELS}
 * @param schedule        {@code null} in older documents, read as {@link Schedule#DEFAULT}
 * @param language        {@code null} in older documents, read as {@link MainLanguage#EN}
 * @param version         the optimistic lock version; {@code null} before versioning until the startup sets it
 */
@Document(SettingsDocument.COLLECTION)
public record SettingsDocument(
        @Id String id,
        TitleRulesDocument titleRules,
        @Nullable List<String> companySuffixes,
        @Nullable Integer reevaluateDays,
        @Nullable Double dedupThreshold,
        @Nullable List<String> dedupLevelWords,
        @Nullable List<String> dedupReferenceLabels,
        @Nullable ScheduleDocument schedule,
        @Nullable String language,
        @Version @Nullable Long version) {

    public static final String COLLECTION = "settings";

    /** The collection holds this one document. */
    public static final String ID = "settings";

    public static SettingsDocument from(Settings settings) {
        return new SettingsDocument(
                ID,
                TitleRulesDocument.from(settings.titleRules()),
                settings.companySuffixes(),
                settings.reevaluateDays(),
                settings.dedupThreshold(),
                settings.dedupWords().levelWords(),
                settings.dedupWords().referenceLabels(),
                ScheduleDocument.from(settings.schedule()),
                settings.language().key(),
                settings.version());
    }

    // A document the domain refuses is a fault of the store, not of a client.
    public Settings toDomain() {
        try {
            return restore();
        } catch (InvalidValueException e) {
            throw new IllegalStateException(e.getMessage(), e);
        }
    }

    private Settings restore() {
        List<String> suffixes = companySuffixes;
        Integer days = reevaluateDays;
        Double threshold = dedupThreshold;
        List<String> levelWords = dedupLevelWords;
        List<String> referenceLabels = dedupReferenceLabels;
        ScheduleDocument storedSchedule = schedule;
        String storedLanguage = language;
        return new Settings(
                titleRules.toDomain(),
                suffixes == null ? Settings.DEFAULT_COMPANY_SUFFIXES : suffixes,
                days == null ? Settings.DEFAULT_REEVALUATE_DAYS : days,
                threshold == null ? Settings.DEFAULT_DEDUP_THRESHOLD : threshold,
                new DuplicateWords(
                        levelWords == null ? DuplicateWords.DEFAULT_LEVEL_WORDS : levelWords,
                        referenceLabels == null ? DuplicateWords.DEFAULT_REFERENCE_LABELS : referenceLabels),
                storedSchedule == null ? Schedule.DEFAULT : storedSchedule.toDomain(),
                storedLanguage == null ? MainLanguage.EN : MainLanguage.of(storedLanguage),
                version);
    }

    record TitleRulesDocument(List<String> pass, List<String> fail, List<String> overrides) {

        static TitleRulesDocument from(TitleRules rules) {
            return new TitleRulesDocument(rules.pass(), rules.fail(), rules.overrides());
        }

        TitleRules toDomain() {
            return new TitleRules(pass, fail, overrides);
        }
    }

    record ScheduleDocument(boolean enabled, String cron, String zone) {

        static ScheduleDocument from(Schedule schedule) {
            return new ScheduleDocument(schedule.enabled(), schedule.cron(), schedule.zone());
        }

        Schedule toDomain() {
            return new Schedule(enabled, cron, zone);
        }
    }
}
