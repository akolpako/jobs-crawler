package io.github.akolpako.jobscrawler.wiring;

import io.github.akolpako.jobscrawler.application.collect.CollectJournal;
import io.github.akolpako.jobscrawler.application.collect.SourceAdapters;
import io.github.akolpako.jobscrawler.application.collect.SourceUsage;
import io.github.akolpako.jobscrawler.application.config.ArchiveImportService;
import io.github.akolpako.jobscrawler.application.config.ArchivePreview;
import io.github.akolpako.jobscrawler.application.config.ConfigImport;
import io.github.akolpako.jobscrawler.application.config.ConfigStores;
import io.github.akolpako.jobscrawler.application.config.ConfigurationService;
import io.github.akolpako.jobscrawler.application.config.ExportService;
import io.github.akolpako.jobscrawler.application.config.FullExportService;
import io.github.akolpako.jobscrawler.application.config.FullImport;
import io.github.akolpako.jobscrawler.application.config.ImportLocks;
import io.github.akolpako.jobscrawler.application.config.PresetService;
import io.github.akolpako.jobscrawler.application.config.SchemaMigrationService;
import io.github.akolpako.jobscrawler.application.config.SchemaSteps;
import io.github.akolpako.jobscrawler.application.config.SourceLimitsReset;
import io.github.akolpako.jobscrawler.application.config.SourceRemoval;
import io.github.akolpako.jobscrawler.application.config.TitleAuditService;
import io.github.akolpako.jobscrawler.application.cv.CvAdviceJournal;
import io.github.akolpako.jobscrawler.application.evaluation.BuiltInJournal;
import io.github.akolpako.jobscrawler.application.port.in.company.LinkCompaniesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.config.ConfigureUseCase;
import io.github.akolpako.jobscrawler.application.port.in.config.MigrateSchemaUseCase;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.ManageCriteriaUseCase;
import io.github.akolpako.jobscrawler.application.port.in.place.RecordSpellingsUseCase;
import io.github.akolpako.jobscrawler.application.port.out.collect.CollectLock;
import io.github.akolpako.jobscrawler.application.port.out.company.CompanyRepository;
import io.github.akolpako.jobscrawler.application.port.out.config.ConfigArchiveReader;
import io.github.akolpako.jobscrawler.application.port.out.config.ConfigArchiveWriter;
import io.github.akolpako.jobscrawler.application.port.out.config.DatabaseArchiveLoader;
import io.github.akolpako.jobscrawler.application.port.out.config.DatabaseArchiveWriter;
import io.github.akolpako.jobscrawler.application.port.out.config.LegacyDocuments;
import io.github.akolpako.jobscrawler.application.port.out.config.SchemaStore;
import io.github.akolpako.jobscrawler.application.port.out.config.SettingsRepository;
import io.github.akolpako.jobscrawler.application.port.out.config.SourceConfigRepository;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CriteriaRepository;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.EvaluateLock;
import io.github.akolpako.jobscrawler.application.port.out.place.PlaceRepository;
import io.github.akolpako.jobscrawler.application.port.out.run.RunRepository;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyRepository;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** The beans of the settings, sources, preset, export, import and schema. */
@Configuration(proxyBeanMethods = false)
class ConfigUseCaseConfiguration {

    @Bean
    ConfigStores configStores(
            SourceConfigRepository sources,
            SettingsRepository settings,
            CriteriaRepository criteria,
            CompanyRepository companies) {
        return new ConfigStores(sources, settings, criteria, companies);
    }

    @Bean
    PresetService presetService(ConfigArchiveReader reader, ConfigStores stores, Clock clock) {
        return new PresetService(reader, stores, clock);
    }

    @Bean
    ExportService exportService(ConfigStores stores, SchemaStore schema, ConfigArchiveWriter writer, Clock clock) {
        return new ExportService(stores, schema, writer, clock);
    }

    @Bean
    FullExportService fullExportService(SchemaStore schema, DatabaseArchiveWriter writer, Clock clock) {
        return new FullExportService(schema, writer, clock);
    }

    @Bean
    ConfigImport configImport(ConfigStores stores, ManageCriteriaUseCase criteria) {
        return new ConfigImport(stores, criteria);
    }

    @Bean
    FullImport fullImport(
            DatabaseArchiveLoader loader,
            SchemaStore schema,
            MigrateSchemaUseCase migrate,
            ConfigureUseCase configure,
            ImportLocks locks) {
        return new FullImport(loader, schema, migrate, configure, locks);
    }

    @Bean
    ImportLocks importLocks(
            CollectLock collectLock,
            CollectJournal journal,
            EvaluateLock evaluateLock,
            BuiltInJournal evaluateJournal,
            CvAdviceJournal cvAdviceJournal) {
        return new ImportLocks(collectLock, journal, evaluateLock, evaluateJournal, cvAdviceJournal);
    }

    @Bean
    ArchivePreview archivePreview(
            DatabaseArchiveLoader loader,
            ConfigArchiveReader configReader,
            ManageCriteriaUseCase criteria,
            SourceConfigRepository sources,
            SourceAdapters adapters) {
        return new ArchivePreview(loader, configReader, criteria, sources, adapters);
    }

    @Bean
    ArchiveImportService archiveImportService(
            DatabaseArchiveLoader loader,
            ConfigArchiveReader configReader,
            ConfigImport configImport,
            FullImport fullImport,
            ArchivePreview archivePreview) {
        return new ArchiveImportService(loader, configReader, configImport, fullImport, archivePreview);
    }

    @Bean
    SchemaMigrationService schemaMigrationService(
            SchemaStore schema,
            LegacyDocuments legacy,
            LinkCompaniesUseCase companies,
            ManageCriteriaUseCase criteria,
            RecordSpellingsUseCase spellings) {
        return new SchemaMigrationService(
                schema, SchemaSteps.of(legacy, companies, criteria, spellings), Thread::sleep);
    }

    @Bean
    ConfigurationService configurationService(
            SettingsRepository settings,
            SourceConfigRepository sources,
            SourceAdapters adapters,
            SourceUsage usage,
            PlaceRepository places) {
        return new ConfigurationService(settings, sources, adapters, usage, places);
    }

    @Bean
    SourceLimitsReset sourceLimitsReset(
            SourceConfigRepository sources,
            SourceAdapters adapters,
            CollectLock collectLock,
            CollectJournal journal,
            SourceUsage usage) {
        return new SourceLimitsReset(sources, adapters, collectLock, journal, usage);
    }

    @Bean
    SourceRemoval sourceRemoval(SourceConfigRepository sources, SourceAdapters adapters, RunRepository runs) {
        return new SourceRemoval(sources, adapters, runs);
    }

    @Bean
    TitleAuditService titleAuditService(SettingsRepository settings, VacancyRepository vacancies) {
        return new TitleAuditService(settings, vacancies);
    }
}
