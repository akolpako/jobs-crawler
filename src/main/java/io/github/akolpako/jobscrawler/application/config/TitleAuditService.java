package io.github.akolpako.jobscrawler.application.config;

import io.github.akolpako.jobscrawler.application.port.in.config.AuditTitleRulesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.shared.SettingsNotConfiguredException;
import io.github.akolpako.jobscrawler.application.port.out.config.SettingsRepository;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyRepository;
import io.github.akolpako.jobscrawler.domain.config.Settings;
import io.github.akolpako.jobscrawler.domain.config.TitleAudit;
import io.github.akolpako.jobscrawler.domain.config.TitleRules;
import io.github.akolpako.jobscrawler.domain.config.TitleRulesChange;

/** Judges the stored titles by the title rules on every call; the report is never stored. */
public final class TitleAuditService implements AuditTitleRulesUseCase {

    private final SettingsRepository settings;
    private final VacancyRepository vacancies;

    public TitleAuditService(SettingsRepository settings, VacancyRepository vacancies) {
        this.settings = settings;
        this.vacancies = vacancies;
    }

    @Override
    public TitleAudit audit() {
        return TitleAudit.of(savedRules(), vacancies.findTitles());
    }

    @Override
    public TitleRulesChange preview(TitleRules changed) {
        return TitleRulesChange.between(savedRules(), changed, vacancies.findTitles());
    }

    private TitleRules savedRules() {
        return settings.find().map(Settings::titleRules).orElseThrow(SettingsNotConfiguredException::new);
    }
}
