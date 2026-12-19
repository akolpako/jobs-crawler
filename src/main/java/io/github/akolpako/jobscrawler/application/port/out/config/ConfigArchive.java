package io.github.akolpako.jobscrawler.application.port.out.config;

import io.github.akolpako.jobscrawler.domain.company.Company;
import io.github.akolpako.jobscrawler.domain.config.Settings;
import io.github.akolpako.jobscrawler.domain.config.SourceConfig;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * The contents of a {@code config} archive: everything a user configures, without vacancies.
 *
 * <p>A preset is such an archive unpacked into a directory.
 *
 * @param criteria  the active criteria, without their version: saving them makes a new version; {@code null} when
 *                  the archive has none
 * @param companies without ids and without briefs, which belong to a {@code full} archive
 */
public record ConfigArchive(
        List<SourceConfig> sources,
        Settings settings,
        @Nullable Criteria criteria,
        List<Company> companies) {

    public ConfigArchive {
        sources = List.copyOf(sources);
        Objects.requireNonNull(settings, "settings");
        companies = List.copyOf(companies);
        for (Company company : companies) {
            if (company.id() != null) {
                throw new IllegalArgumentException("A config archive holds companies without ids");
            }
        }
    }

    public ArchivedSwitches switches() {
        List<String> enabled = sources.stream()
                .filter(SourceConfig::enabled)
                .map(SourceConfig::id)
                .toList();
        return new ArchivedSwitches(enabled, settings.schedule().enabled());
    }
}
