package io.github.akolpako.jobscrawler.application.config;

import io.github.akolpako.jobscrawler.application.port.in.collect.CollectionInProgressException;
import io.github.akolpako.jobscrawler.application.port.in.config.ArchiveImport;
import io.github.akolpako.jobscrawler.application.port.in.config.ArchiveScope;
import io.github.akolpako.jobscrawler.application.port.in.config.ConfigureUseCase;
import io.github.akolpako.jobscrawler.application.port.in.config.MigrateSchemaUseCase;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.EvaluationRunningException;
import io.github.akolpako.jobscrawler.application.port.out.collect.CollectLock;
import io.github.akolpako.jobscrawler.application.port.out.config.ArchiveManifest;
import io.github.akolpako.jobscrawler.application.port.out.config.DatabaseArchiveLoader;
import io.github.akolpako.jobscrawler.application.port.out.config.SchemaStore;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.EvaluateLock;
import java.nio.file.Path;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Puts a {@code full} archive in place of the database with the collect lock and the lock of the built-in evaluation
 * held, so that neither writes in between, and then does what a start does: the schema steps from the archive's
 * schema on, the collect runs, the runs of the built-in evaluation and the calls for CV advice the archive holds
 * {@code running} failed, the
 * indexes, and the default config, switched off, of every source adapter the archive holds no config of. The schema
 * number goes down to the archive's before the collections are replaced: an import cut short leaves a number from which
 * the next start runs the steps again.
 */
public class FullImport {

    private static final Logger log = LoggerFactory.getLogger(FullImport.class);

    private final DatabaseArchiveLoader loader;
    private final SchemaStore schema;
    private final MigrateSchemaUseCase migrate;
    private final ConfigureUseCase configure;
    private final ImportLocks locks;

    public FullImport(
            DatabaseArchiveLoader loader,
            SchemaStore schema,
            MigrateSchemaUseCase migrate,
            ConfigureUseCase configure,
            ImportLocks locks) {
        this.loader = loader;
        this.schema = schema;
        this.migrate = migrate;
        this.configure = configure;
        this.locks = locks;
    }

    /**
     * @throws CollectionInProgressException when a collection goes
     * @throws EvaluationRunningException    when a run of the built-in evaluation goes
     */
    ArchiveImport apply(Path archive, ArchiveManifest manifest) {
        CollectLock.Held held = locks.collect()
                .tryAcquire()
                .orElseThrow(() ->
                        new CollectionInProgressException(locks.collectJournal().runningIds()));
        try {
            return applyEvaluateLocked(archive, manifest);
        } finally {
            held.release();
        }
    }

    private ArchiveImport applyEvaluateLocked(Path archive, ArchiveManifest manifest) {
        EvaluateLock.Held held = locks.evaluate()
                .tryAcquire()
                .orElseThrow(() ->
                        new EvaluationRunningException(locks.evaluateJournal().runningIds()));
        try {
            loader.stage(archive, manifest);
            schema.reset(manifest.schemaVersion());
            loader.replace();
            int current = migrate.migrate();
            int failed = locks.collectJournal().failRunning()
                    + locks.evaluateJournal().closeInterrupted()
                    + locks.cvAdviceJournal().closeAllInterrupted();
            loader.createIndexes();
            addMissingSources();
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

    private void addMissingSources() {
        List<String> added = configure.addMissingSources();
        if (!added.isEmpty()) {
            log.info("Added switched off sources for the adapters without a config: {}", added);
        }
    }
}
