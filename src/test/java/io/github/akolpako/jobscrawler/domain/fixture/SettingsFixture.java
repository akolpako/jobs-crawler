package io.github.akolpako.jobscrawler.domain.fixture;

import io.github.akolpako.jobscrawler.domain.config.Schedule;
import io.github.akolpako.jobscrawler.domain.config.Settings;
import io.github.akolpako.jobscrawler.domain.config.TitleRules;
import io.github.akolpako.jobscrawler.domain.duplicate.DuplicateWords;
import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import java.util.List;
import org.jspecify.annotations.Nullable;

public final class SettingsFixture {

    private TitleRules titleRules = new TitleRules(List.of("java", "entwickler"), List.of("junior"), List.of("java"));
    private List<String> companySuffixes = List.of("AG", "GmbH", "(Schweiz)");
    private int reevaluateDays = 60;
    private double dedupThreshold = 0.9;
    private DuplicateWords dedupWords = DuplicateWords.defaults();
    private Schedule schedule = new Schedule(true, "0 0 7 * * *", "Europe/Zurich");
    private MainLanguage language = MainLanguage.EN;
    private @Nullable Long version;

    private SettingsFixture() {}

    public static SettingsFixture create() {
        return new SettingsFixture();
    }

    public SettingsFixture withTitleRules(TitleRules titleRules) {
        this.titleRules = titleRules;
        return this;
    }

    public SettingsFixture withCompanySuffixes(String... companySuffixes) {
        this.companySuffixes = List.of(companySuffixes);
        return this;
    }

    public SettingsFixture withReevaluateDays(int reevaluateDays) {
        this.reevaluateDays = reevaluateDays;
        return this;
    }

    public SettingsFixture withDedupThreshold(double dedupThreshold) {
        this.dedupThreshold = dedupThreshold;
        return this;
    }

    public SettingsFixture withDedupWords(DuplicateWords dedupWords) {
        this.dedupWords = dedupWords;
        return this;
    }

    public SettingsFixture withSchedule(Schedule schedule) {
        this.schedule = schedule;
        return this;
    }

    /** As a repository returns it; {@code null}, as before the first save, unless set. */
    /** The zone of the schedule, which is the zone of the days of the pipeline; the cron stays. */
    public SettingsFixture withZone(String zone) {
        this.schedule = new Schedule(schedule.enabled(), schedule.cron(), zone);
        return this;
    }

    public SettingsFixture withLanguage(MainLanguage language) {
        this.language = language;
        return this;
    }

    public SettingsFixture withVersion(long version) {
        this.version = version;
        return this;
    }

    public Settings build() {
        return new Settings(
                titleRules, companySuffixes, reevaluateDays, dedupThreshold, dedupWords, schedule, language, version);
    }
}
