package io.github.akolpako.jobscrawler.application.port.in.config;

import io.github.akolpako.jobscrawler.application.port.in.shared.SettingsNotConfiguredException;
import io.github.akolpako.jobscrawler.domain.config.TitleAudit;
import io.github.akolpako.jobscrawler.domain.config.TitleRules;
import io.github.akolpako.jobscrawler.domain.config.TitleRulesChange;

/**
 * What the title rules do to the titles of the stored vacancies. Nothing is stored: the rules are edited blind
 * otherwise, since the dropped titles are never read.
 */
public interface AuditTitleRulesUseCase {

    /**
     * The saved rules applied to the stored titles.
     *
     * @throws SettingsNotConfiguredException when no settings are stored yet
     */
    TitleAudit audit();

    /**
     * What saving {@code changed} would do to the stored titles, against the saved rules.
     *
     * @throws SettingsNotConfiguredException when no settings are stored yet
     */
    TitleRulesChange preview(TitleRules changed);
}
