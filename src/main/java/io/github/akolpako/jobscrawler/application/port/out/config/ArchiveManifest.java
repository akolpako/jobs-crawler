package io.github.akolpako.jobscrawler.application.port.out.config;

import io.github.akolpako.jobscrawler.application.port.in.config.ArchiveScope;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Objects;
import java.util.SequencedMap;
import org.jspecify.annotations.Nullable;

/**
 * The manifest of an archive.
 *
 * @param schemaVersion from 1 up to this server's
 * @param exportedAt    for information only; {@code null} when the manifest gives none
 * @param counts        documents by collection, in the order of the manifest; a collection it leaves out has none
 */
public record ArchiveManifest(
        ArchiveScope scope, int schemaVersion, @Nullable String exportedAt, SequencedMap<String, Long> counts) {

    public ArchiveManifest {
        Objects.requireNonNull(scope, "scope");
        counts = Collections.unmodifiableSequencedMap(new LinkedHashMap<>(counts));
    }

    public long count(String collection) {
        return counts.getOrDefault(collection, 0L);
    }
}
