package io.github.akolpako.jobscrawler.application.config;

import io.github.akolpako.jobscrawler.application.port.in.config.ArchiveImport;
import io.github.akolpako.jobscrawler.application.port.in.config.ImportArchiveUseCase;
import io.github.akolpako.jobscrawler.application.port.in.config.ImportPreview;
import io.github.akolpako.jobscrawler.application.port.out.config.ArchiveManifest;
import io.github.akolpako.jobscrawler.application.port.out.config.ConfigArchiveReader;
import io.github.akolpako.jobscrawler.application.port.out.config.DatabaseArchiveLoader;
import java.nio.file.Path;

/** Reads the scope from the manifest and hands the archive to the import of that scope. */
public class ArchiveImportService implements ImportArchiveUseCase {

    private final DatabaseArchiveLoader loader;
    private final ConfigArchiveReader configReader;
    private final ConfigImport configImport;
    private final FullImport fullImport;
    private final ArchivePreview archivePreview;

    public ArchiveImportService(
            DatabaseArchiveLoader loader,
            ConfigArchiveReader configReader,
            ConfigImport configImport,
            FullImport fullImport,
            ArchivePreview archivePreview) {
        this.loader = loader;
        this.configReader = configReader;
        this.configImport = configImport;
        this.fullImport = fullImport;
        this.archivePreview = archivePreview;
    }

    @Override
    public ImportPreview preview(Path archive) {
        return archivePreview.of(archive);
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
