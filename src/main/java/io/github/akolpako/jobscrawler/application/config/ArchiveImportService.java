package io.github.akolpako.jobscrawler.application.config;

import io.github.akolpako.jobscrawler.application.port.in.config.ArchiveImport;
import io.github.akolpako.jobscrawler.application.port.in.config.CollectionCount;
import io.github.akolpako.jobscrawler.application.port.in.config.ImportArchiveUseCase;
import io.github.akolpako.jobscrawler.application.port.in.config.ImportPreview;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.ManageCriteriaUseCase;
import io.github.akolpako.jobscrawler.application.port.out.config.ArchiveManifest;
import io.github.akolpako.jobscrawler.application.port.out.config.ConfigArchive;
import io.github.akolpako.jobscrawler.application.port.out.config.ConfigArchiveReader;
import io.github.akolpako.jobscrawler.application.port.out.config.DatabaseArchiveLoader;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria;
import java.nio.file.Path;
import java.util.List;

/** Reads the scope from the manifest and hands the archive to the import of that scope. */
public class ArchiveImportService implements ImportArchiveUseCase {

    private final DatabaseArchiveLoader loader;
    private final ConfigArchiveReader configReader;
    private final ConfigImport configImport;
    private final FullImport fullImport;
    private final ManageCriteriaUseCase criteria;

    public ArchiveImportService(
            DatabaseArchiveLoader loader,
            ConfigArchiveReader configReader,
            ConfigImport configImport,
            FullImport fullImport,
            ManageCriteriaUseCase criteria) {
        this.loader = loader;
        this.configReader = configReader;
        this.configImport = configImport;
        this.fullImport = fullImport;
        this.criteria = criteria;
    }

    @Override
    public ImportPreview preview(Path archive) {
        ArchiveManifest manifest = loader.manifest(archive);
        int reevaluation = switch (manifest.scope()) {
            case CONFIG -> reevaluation(configReader.read(archive));
            case FULL -> {
                loader.check(archive, manifest);
                yield 0;
            }
        };
        List<CollectionCount> collections = loader.storedCounts(manifest.scope()).entrySet().stream()
                .map(stored -> new CollectionCount(stored.getKey(), manifest.count(stored.getKey()), stored.getValue()))
                .toList();
        return new ImportPreview(
                manifest.scope(), manifest.schemaVersion(), manifest.exportedAt(), collections, reevaluation);
    }

    private int reevaluation(ConfigArchive archive) {
        Criteria archived = archive.criteria();
        return archived == null
                ? 0
                : criteria.reevaluationCount(archived, archive.settings().reevaluateDays());
    }

    @Override
    public ArchiveImport importArchive(Path archive) {
        ArchiveManifest manifest = loader.manifest(archive);
        return switch (manifest.scope()) {
            case CONFIG -> configImport.apply(configReader.read(archive), manifest.schemaVersion());
            case FULL -> fullImport.apply(archive, manifest);
        };
    }
}
