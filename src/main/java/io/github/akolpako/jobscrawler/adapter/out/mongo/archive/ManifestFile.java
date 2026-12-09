package io.github.akolpako.jobscrawler.adapter.out.mongo.archive;

import io.github.akolpako.jobscrawler.application.config.SchemaSteps;
import io.github.akolpako.jobscrawler.application.port.in.config.ArchiveScope;
import io.github.akolpako.jobscrawler.application.port.out.config.ArchiveManifest;
import io.github.akolpako.jobscrawler.application.port.out.config.ArchiveRefusal;
import io.github.akolpako.jobscrawler.application.port.out.config.InvalidArchiveException;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.SequencedMap;
import java.util.stream.Collectors;
import org.bson.Document;

/** The {@code manifest.json} of an archive of either scope; the archive's files are checked against it elsewhere. */
final class ManifestFile {

    static final String NAME = "manifest.json";

    private ManifestFile() {}

    static ArchiveManifest read(Path directory) {
        Path path = directory.resolve(NAME);
        if (!Files.isRegularFile(path)) {
            throw new InvalidArchiveException(ArchiveRefusal.MANIFEST_NOT_FOUND.with(NAME));
        }
        Document manifest = parse(path);
        Object version = manifest.get("schemaVersion");
        if (!(version instanceof Integer schemaVersion) || schemaVersion < 1) {
            throw new InvalidArchiveException(ArchiveRefusal.SCHEMA_VERSION.with(NAME, String.valueOf(version)));
        }
        if (schemaVersion > SchemaSteps.LATEST) {
            throw new InvalidArchiveException(
                    ArchiveRefusal.SCHEMA_TOO_NEW.with(NAME, schemaVersion, SchemaSteps.LATEST));
        }
        Object scopeKey = manifest.get("scope");
        ArchiveScope scope = ArchiveScope.of(String.valueOf(scopeKey))
                .orElseThrow(() -> new InvalidArchiveException(ArchiveRefusal.SCOPE.with(
                        NAME,
                        Arrays.stream(ArchiveScope.values())
                                .map(ArchiveScope::key)
                                .collect(Collectors.joining("', '", "'", "'")),
                        String.valueOf(scopeKey))));
        Object exportedAt = manifest.get("exportedAt");
        return new ArchiveManifest(
                scope, schemaVersion, exportedAt instanceof String text ? text : null, counts(manifest));
    }

    private static SequencedMap<String, Long> counts(Document manifest) {
        if (!(manifest.get("counts") instanceof Document countsDocument)) {
            throw new InvalidArchiveException(ArchiveRefusal.COUNTS.with(NAME));
        }
        SequencedMap<String, Long> counts = new LinkedHashMap<>();
        countsDocument.forEach((collection, count) -> {
            if (!(count instanceof Integer || count instanceof Long) || ((Number) count).longValue() < 0) {
                throw new InvalidArchiveException(ArchiveRefusal.COUNT.with(NAME, collection, String.valueOf(count)));
            }
            counts.put(collection, ((Number) count).longValue());
        });
        return counts;
    }

    private static Document parse(Path path) {
        try {
            return Document.parse(Files.readString(path, StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read " + path, e);
        } catch (RuntimeException e) {
            throw new InvalidArchiveException(ArchiveRefusal.NOT_JSON.with(NAME, String.valueOf(e.getMessage())), e);
        }
    }
}
