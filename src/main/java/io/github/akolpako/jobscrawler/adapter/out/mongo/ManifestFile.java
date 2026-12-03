package io.github.akolpako.jobscrawler.adapter.out.mongo;

import io.github.akolpako.jobscrawler.application.config.SchemaSteps;
import io.github.akolpako.jobscrawler.application.port.in.config.ArchiveScope;
import io.github.akolpako.jobscrawler.application.port.out.config.ArchiveManifest;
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
            throw new InvalidArchiveException(NAME + " not found: the archive is cut off or not an archive");
        }
        Document manifest = parse(path);
        Object version = manifest.get("schemaVersion");
        if (!(version instanceof Integer schemaVersion) || schemaVersion < 1) {
            throw new InvalidArchiveException(NAME + ": schemaVersion must be a positive integer, got " + version);
        }
        if (schemaVersion > SchemaSteps.LATEST) {
            throw new InvalidArchiveException(NAME + ": schemaVersion " + schemaVersion
                    + " is newer than this server's " + SchemaSteps.LATEST + "; update the server");
        }
        Object scopeKey = manifest.get("scope");
        ArchiveScope scope = ArchiveScope.of(String.valueOf(scopeKey))
                .orElseThrow(() -> new InvalidArchiveException(NAME + ": scope must be one of "
                        + Arrays.stream(ArchiveScope.values())
                                .map(ArchiveScope::key)
                                .collect(Collectors.joining("', '", "'", "'"))
                        + ", got " + scopeKey));
        Object exportedAt = manifest.get("exportedAt");
        return new ArchiveManifest(
                scope, schemaVersion, exportedAt instanceof String text ? text : null, counts(manifest));
    }

    private static SequencedMap<String, Long> counts(Document manifest) {
        if (!(manifest.get("counts") instanceof Document countsDocument)) {
            throw new InvalidArchiveException(NAME + ": counts must be an object");
        }
        SequencedMap<String, Long> counts = new LinkedHashMap<>();
        countsDocument.forEach((collection, count) -> {
            if (!(count instanceof Integer || count instanceof Long) || ((Number) count).longValue() < 0) {
                throw new InvalidArchiveException(
                        NAME + ": count of " + collection + " must be a non-negative integer, got " + count);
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
            throw new InvalidArchiveException(NAME + ": not valid Extended JSON: " + e.getMessage(), e);
        }
    }
}
