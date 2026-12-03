package io.github.akolpako.jobscrawler.application.config;

import io.github.akolpako.jobscrawler.application.port.in.config.ConfigExport;
import io.github.akolpako.jobscrawler.application.port.in.config.ExportConfigUseCase;
import io.github.akolpako.jobscrawler.application.port.in.shared.SettingsNotConfiguredException;
import io.github.akolpako.jobscrawler.application.port.out.company.CompanyRepository;
import io.github.akolpako.jobscrawler.application.port.out.config.ConfigArchive;
import io.github.akolpako.jobscrawler.application.port.out.config.ConfigArchiveWriter;
import io.github.akolpako.jobscrawler.application.port.out.config.SchemaStore;
import io.github.akolpako.jobscrawler.application.port.out.config.SettingsRepository;
import io.github.akolpako.jobscrawler.application.port.out.config.SourceConfigRepository;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CriteriaRepository;
import io.github.akolpako.jobscrawler.domain.company.Company;
import io.github.akolpako.jobscrawler.domain.config.Settings;
import io.github.akolpako.jobscrawler.domain.config.SourceConfig;
import io.github.akolpako.jobscrawler.domain.evaluation.CriteriaVersion;
import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;

/**
 * Reads each collection once; the parts are not read at one moment, which matters as little as for an export taken a
 * second later. Versions of the store are left out: a load stores the parts anew. The schema version is the one the
 * database is at.
 */
public class ExportService implements ExportConfigUseCase {

    private final SourceConfigRepository sources;
    private final SettingsRepository settings;
    private final CriteriaRepository criteria;
    private final CompanyRepository companies;
    private final SchemaStore schema;
    private final ConfigArchiveWriter writer;
    private final Clock clock;

    public ExportService(ConfigStores stores, SchemaStore schema, ConfigArchiveWriter writer, Clock clock) {
        this.sources = stores.sources();
        this.settings = stores.settings();
        this.criteria = stores.criteria();
        this.companies = stores.companies();
        this.schema = schema;
        this.writer = writer;
        this.clock = clock;
    }

    @Override
    public ConfigExport exportConfig() {
        Settings stored = settings.find().orElseThrow(SettingsNotConfiguredException::new);
        ConfigArchive archive = new ConfigArchive(
                sources.findAll().stream()
                        .sorted(Comparator.comparing(SourceConfig::id))
                        .map(source -> source.withVersion(null))
                        .toList(),
                stored.withVersion(null),
                criteria.findActive().map(CriteriaVersion::criteria).orElse(null),
                companies.findAll().stream().map(Company::asConfig).toList());
        Instant now = clock.instant();
        return new ConfigExport(now, writer.write(archive, schema.version(), now));
    }
}
