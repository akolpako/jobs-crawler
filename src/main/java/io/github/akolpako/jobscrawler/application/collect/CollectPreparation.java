package io.github.akolpako.jobscrawler.application.collect;

import io.github.akolpako.jobscrawler.application.port.in.collect.CollectCommand;
import io.github.akolpako.jobscrawler.application.port.in.shared.SettingsNotConfiguredException;
import io.github.akolpako.jobscrawler.application.port.out.config.SettingsRepository;
import io.github.akolpako.jobscrawler.application.port.out.tracker.ApplicationRepository;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.TitleRejection;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyRepository;
import io.github.akolpako.jobscrawler.application.vacancy.VacancyChanges;
import io.github.akolpako.jobscrawler.domain.config.Settings;
import io.github.akolpako.jobscrawler.domain.config.TitleRules;
import io.github.akolpako.jobscrawler.domain.tracker.Application;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Gets a collection ready before its sources are searched: re-applies the title rules to rejected vacancies, reads
 * the links already applied to and stores a run for every selected source.
 */
public final class CollectPreparation {

    private final SettingsRepository settings;
    private final SourceSelection selection;
    private final VacancyRepository vacancies;
    private final ApplicationRepository applications;
    private final LaunchRuns launchRuns;

    public CollectPreparation(
            SettingsRepository settings,
            SourceSelection selection,
            VacancyRepository vacancies,
            ApplicationRepository applications,
            LaunchRuns launchRuns) {
        this.settings = settings;
        this.selection = selection;
        this.vacancies = vacancies;
        this.applications = applications;
        this.launchRuns = launchRuns;
    }

    PreparedLaunch prepare(CollectCommand command, Instant now) {
        Settings current = settings.find().orElseThrow(SettingsNotConfiguredException::new);
        List<SelectedSource> selected = selection.select(command);
        if (!command.dryRun()) {
            reconsiderTitles(current.titleRules(), now);
        }
        Set<String> appliedLinks = applications.findAll().stream()
                .map(Application::link)
                .filter(Objects::nonNull)
                .collect(Collectors.toUnmodifiableSet());
        return launchRuns.open(selected, command, current, appliedLinks, now);
    }

    /**
     * Re-applies the title rules to rejected vacancies before any search, one vacancy at a time; a vacancy someone
     * changed meanwhile is read again. A vacancy still rejected gets the word that rejects it now, so vacancies stored
     * before the word was recorded get it too.
     */
    private void reconsiderTitles(TitleRules rules, Instant now) {
        for (TitleRejection found : vacancies.findTitleRejections()) {
            if (rules.outdated(found.role(), found.failWord())) {
                VacancyChanges.change(
                        vacancies,
                        found.id(),
                        vacancy -> vacancy.status() == VacancyStatus.TITLE_REJECTED,
                        vacancy -> vacancy.reconsiderTitle(rules, now));
            }
        }
    }
}
