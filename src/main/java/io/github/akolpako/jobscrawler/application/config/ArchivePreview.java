package io.github.akolpako.jobscrawler.application.config;

import io.github.akolpako.jobscrawler.application.collect.SourceAdapters;
import io.github.akolpako.jobscrawler.application.port.in.config.CollectionCount;
import io.github.akolpako.jobscrawler.application.port.in.config.ImportPreview;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.ManageCriteriaUseCase;
import io.github.akolpako.jobscrawler.application.port.out.config.ArchiveManifest;
import io.github.akolpako.jobscrawler.application.port.out.config.ArchivedSwitches;
import io.github.akolpako.jobscrawler.application.port.out.config.ConfigArchive;
import io.github.akolpako.jobscrawler.application.port.out.config.ConfigArchiveReader;
import io.github.akolpako.jobscrawler.application.port.out.config.DatabaseArchiveLoader;
import io.github.akolpako.jobscrawler.application.port.out.config.SourceConfigRepository;
import io.github.akolpako.jobscrawler.domain.config.SourceConfig;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria;
import java.nio.file.Path;
import java.util.List;

/** Compares an archive with the database for the preview of its import; writes nothing. */
public class ArchivePreview {

    private final DatabaseArchiveLoader loader;
    private final ConfigArchiveReader configReader;
    private final ManageCriteriaUseCase criteria;
    private final SourceConfigRepository sources;
    private final SourceAdapters adapters;

    public ArchivePreview(
            DatabaseArchiveLoader loader,
            ConfigArchiveReader configReader,
            ManageCriteriaUseCase criteria,
            SourceConfigRepository sources,
            SourceAdapters adapters) {
        this.loader = loader;
        this.configReader = configReader;
        this.criteria = criteria;
        this.sources = sources;
        this.adapters = adapters;
    }

    ImportPreview of(Path archive) {
        ArchiveManifest manifest = loader.manifest(archive);
        Contents contents = switch (manifest.scope()) {
            case CONFIG -> contents(configReader.read(archive));
            case FULL -> {
                loader.check(archive, manifest);
                yield new Contents(0, loader.switches(archive, manifest));
            }
        };
        List<CollectionCount> collections = loader.storedCounts(manifest.scope()).entrySet().stream()
                .map(stored -> new CollectionCount(stored.getKey(), manifest.count(stored.getKey()), stored.getValue()))
                .toList();
        return new ImportPreview(
                manifest.scope(),
                manifest.schemaVersion(),
                manifest.exportedAt(),
                collections,
                contents.reevaluation(),
                switchedOn(contents.switches().enabledSources()),
                contents.switches().scheduleEnabled());
    }

    private Contents contents(ConfigArchive archive) {
        Criteria archived = archive.criteria();
        int reevaluation = archived == null
                ? 0
                : criteria.reevaluationCount(archived, archive.settings().reevaluateDays());
        return new Contents(reevaluation, archive.switches());
    }

    /** Ordered by source id. A source without an adapter is never collected, so it is not switched on. */
    private List<String> switchedOn(List<String> enabledInArchive) {
        return enabledInArchive.stream()
                .filter(adapters::has)
                .filter(id -> !sources.findById(id).map(SourceConfig::enabled).orElse(false))
                .sorted()
                .toList();
    }

    /** What the preview takes from the files of the archive, which each scope reads its own way. */
    private record Contents(int reevaluation, ArchivedSwitches switches) {}
}
