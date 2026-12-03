package io.github.akolpako.jobscrawler.application.port.in.config;

import java.util.Objects;

/**
 * One collection an import replaces.
 *
 * @param archive documents of the collection in the archive
 * @param stored  documents of the collection in the database now
 */
public record CollectionCount(String collection, long archive, long stored) {

    public CollectionCount {
        Objects.requireNonNull(collection, "collection");
    }
}
