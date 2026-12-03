package io.github.akolpako.jobscrawler.application.config;

import io.github.akolpako.jobscrawler.application.port.in.config.ArchiveImport;
import io.github.akolpako.jobscrawler.application.port.in.config.ArchiveScope;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.ManageCriteriaUseCase;
import io.github.akolpako.jobscrawler.application.port.out.company.CompanyRepository;
import io.github.akolpako.jobscrawler.application.port.out.config.ConfigArchive;
import io.github.akolpako.jobscrawler.application.port.out.config.SettingsRepository;
import io.github.akolpako.jobscrawler.application.port.out.config.SourceConfigRepository;
import io.github.akolpako.jobscrawler.application.shared.OptimisticRetry;
import io.github.akolpako.jobscrawler.domain.config.Settings;
import io.github.akolpako.jobscrawler.domain.config.SourceConfig;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria;
import java.util.LinkedHashMap;
import java.util.SequencedMap;

/**
 * Puts the configuration of a {@code config} archive in place of the stored one. The settings go first: the
 * reevaluation of the criteria and the names of the companies follow the archive's settings. Sources the archive
 * does not hold and companies the database knows stay, so no vacancy loses its company.
 */
public class ConfigImport {

    private final SettingsRepository settings;
    private final SourceConfigRepository sources;
    private final CompanyRepository companies;
    private final ManageCriteriaUseCase criteria;

    public ConfigImport(ConfigStores stores, ManageCriteriaUseCase criteria) {
        this.settings = stores.settings();
        this.sources = stores.sources();
        this.companies = stores.companies();
        this.criteria = criteria;
    }

    ArchiveImport apply(ConfigArchive archive, int schemaVersion) {
        OptimisticRetry.run(() -> replaceSettings(archive.settings()));
        archive.sources().forEach(source -> OptimisticRetry.run(() -> replaceSource(source)));
        Criteria archiveCriteria = archive.criteria();
        if (archiveCriteria != null) {
            criteria.save(archiveCriteria, true);
        }
        int added = CompanyAdditions.add(
                companies, archive.companies(), archive.settings().companyNames());

        SequencedMap<String, Long> written = new LinkedHashMap<>();
        written.put("settings", 1L);
        written.put("sources", (long) archive.sources().size());
        written.put("criteria", archiveCriteria == null ? 0L : 1L);
        written.put("companies", (long) added);
        return new ArchiveImport(ArchiveScope.CONFIG, schemaVersion, written);
    }

    private void replaceSettings(Settings archived) {
        Long version = settings.find().map(Settings::version).orElse(null);
        settings.save(archived.withVersion(version));
    }

    private void replaceSource(SourceConfig archived) {
        Long version =
                sources.findById(archived.id()).map(SourceConfig::version).orElse(null);
        sources.save(archived.withVersion(version));
    }
}
