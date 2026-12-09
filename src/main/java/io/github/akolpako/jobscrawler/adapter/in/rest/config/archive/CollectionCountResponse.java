package io.github.akolpako.jobscrawler.adapter.in.rest.config.archive;

import io.github.akolpako.jobscrawler.application.port.in.config.CollectionCount;

/**
 * @param archive documents in the archive
 * @param stored  documents in the database now
 */
record CollectionCountResponse(String collection, long archive, long stored) {

    static CollectionCountResponse from(CollectionCount count) {
        return new CollectionCountResponse(count.collection(), count.archive(), count.stored());
    }
}
