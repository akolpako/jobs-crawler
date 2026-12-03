package io.github.akolpako.jobscrawler.application.config;

import io.github.akolpako.jobscrawler.application.collect.CollectJournal;
import io.github.akolpako.jobscrawler.application.port.in.collect.CollectionInProgressException;
import io.github.akolpako.jobscrawler.application.port.in.config.ArchiveImport;
import io.github.akolpako.jobscrawler.application.port.in.config.ArchiveScope;
import io.github.akolpako.jobscrawler.application.port.in.config.MigrateSchemaUseCase;
import io.github.akolpako.jobscrawler.application.port.out.collect.CollectLock;
import io.github.akolpako.jobscrawler.application.port.out.config.ArchiveManifest;
import io.github.akolpako.jobscrawler.application.port.out.config.DatabaseArchiveLoader;
import io.github.akolpako.jobscrawler.application.port.out.config.SchemaStore;
import java.nio.file.Path;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Puts a {@code full} archive in place of the database with the collect lock held, so that no collection writes in
 * between, and then does what a start does: the schema steps from the archive's schema on, the collect runs the
 * archive holds {@code running} failed, the indexes. The schema number goes down to the archive's before the
 * collections are replaced: an import cut short leaves a number from which the next start runs the steps again.
 */
public class FullImport {

    private static final Logger log = LoggerFactory.getLogger(FullImport.class);

    private final DatabaseArchiveLoader loader;
    private final SchemaStore schema;
    private final MigrateSchemaUseCase migrate;
    private final CollectLock collectLock;
    private final CollectJournal journal;

    public FullImport(
            DatabaseArchiveLoader loader,
            SchemaStore schema,
            MigrateSchemaUseCase migrate,
            CollectLock collectLock,
            CollectJournal journal) {
        this.loader = loader;
        this.schema = schema;
        this.migrate = migrate;
        this.collectLock = collectLock;
        this.journal = journal;
    }

    ArchiveImport apply(Path archive, ArchiveManifest manifest) {
        CollectLock.Held held =
                collectLock.tryAcquire().orElseThrow(() -> new CollectionInProgressException(journal.runningIds()));
        try {
            loader.stage(archive, manifest);
            schema.reset(manifest.schemaVersion());
            loader.replace();
            int current = migrate.migrate();
            int failed = journal.failRunning();
            loader.createIndexes();
            log.info(
                    "Imported a full archive of schema {}, now at schema {}: {}; {} interrupted run(s) failed",
                    manifest.schemaVersion(),
                    current,
                    manifest.counts(),
                    failed);
            return new ArchiveImport(ArchiveScope.FULL, manifest.schemaVersion(), manifest.counts());
        } finally {
            loader.discard();
            held.release();
        }
    }
}
