package io.github.akolpako.jobscrawler.application.config;

import io.github.akolpako.jobscrawler.application.port.in.config.LoadPresetUseCase;
import io.github.akolpako.jobscrawler.application.port.in.config.PresetLoad;
import io.github.akolpako.jobscrawler.application.port.out.company.CompanyRepository;
import io.github.akolpako.jobscrawler.application.port.out.config.ConfigArchive;
import io.github.akolpako.jobscrawler.application.port.out.config.ConfigArchiveReader;
import io.github.akolpako.jobscrawler.application.port.out.config.SettingsRepository;
import io.github.akolpako.jobscrawler.application.port.out.config.SourceConfigRepository;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CriteriaRepository;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.DuplicateCriteriaVersionException;
import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.domain.config.Settings;
import io.github.akolpako.jobscrawler.domain.config.SourceConfig;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria;
import io.github.akolpako.jobscrawler.domain.evaluation.CriteriaVersion;
import java.nio.file.Path;
import java.time.Clock;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Each part is added on its own, so a load cut short is completed on the next start. The preset's criteria become
 * version 1. Companies are compared by name and aliases with the suffixes of the stored settings. Instances starting
 * together all load the preset: a part another one added first is not added again and not counted.
 */
public class PresetService implements LoadPresetUseCase {

    private final ConfigArchiveReader reader;
    private final SourceConfigRepository sources;
    private final SettingsRepository settings;
    private final CriteriaRepository criteria;
    private final CompanyRepository companies;
    private final Clock clock;

    public PresetService(ConfigArchiveReader reader, ConfigStores stores, Clock clock) {
        this.reader = reader;
        this.sources = stores.sources();
        this.settings = stores.settings();
        this.criteria = stores.criteria();
        this.companies = stores.companies();
        this.clock = clock;
    }

    @Override
    public PresetLoad load(Path preset) {
        ConfigArchive archive = reader.read(preset);

        Settings current = settings.find().orElse(null);
        boolean settingsAdded = false;
        if (current == null) {
            try {
                current = settings.save(archive.settings().withVersion(null));
                settingsAdded = true;
            } catch (ConcurrentUpdateException e) {
                current = settings.find().orElseThrow(() -> e);
            }
        }

        Set<String> storedSources =
                sources.findAll().stream().map(SourceConfig::id).collect(Collectors.toSet());
        int sourcesAdded = 0;
        for (SourceConfig source : archive.sources()) {
            if (!storedSources.contains(source.id()) && added(() -> sources.save(source.withVersion(null)))) {
                sourcesAdded++;
            }
        }

        Criteria presetCriteria = archive.criteria();
        boolean criteriaAdded = presetCriteria != null
                && criteria.findActive().isEmpty()
                && added(() -> criteria.insert(CriteriaVersion.first(presetCriteria, clock.instant())));

        int companiesAdded = CompanyAdditions.add(companies, archive.companies(), current.companyNames());
        return new PresetLoad(settingsAdded, sourcesAdded, criteriaAdded, companiesAdded);
    }

    /** Runs {@code add}; {@code false} when another instance stored the same thing first. */
    private static boolean added(Runnable add) {
        try {
            add.run();
            return true;
        } catch (ConcurrentUpdateException | DuplicateCriteriaVersionException e) {
            return false;
        }
    }
}
