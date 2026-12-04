package io.github.akolpako.jobscrawler.adapter.in.rest.duplicate;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ApiKeys;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.domain.duplicate.TextChunk;

/**
 * A run of words of one kind in a text, by the indices of the text's characters (UTF-16, as in JavaScript); what
 * lies between chunks of different kinds belongs to neither.
 *
 * @param end  the index after its last character
 * @param kind {@code common} (the other text has it), {@code own} or {@code skipped} (a line our adapters append,
 *             not compared)
 */
record ChunkBody(
        int start, int end, @KeysOf(TextChunk.Kind.class) String kind) {

    static ChunkBody from(TextChunk chunk) {
        return new ChunkBody(chunk.start(), chunk.end(), ApiKeys.of(chunk.kind()));
    }
}
