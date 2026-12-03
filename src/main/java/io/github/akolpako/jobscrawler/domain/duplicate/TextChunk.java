package io.github.akolpako.jobscrawler.domain.duplicate;

import java.util.Objects;

/**
 * A run of words of one kind in a text as stored, from the first character of its first word to the last of its last
 * word; what lies between two chunks of different kinds belongs to neither.
 *
 * @param start the index of its first character in the text
 * @param end   the index after its last character in the text
 */
public record TextChunk(int start, int end, Kind kind) {

    public TextChunk {
        if (start < 0 || end <= start) {
            throw new IllegalArgumentException("a chunk spans characters, not " + start + "-" + end);
        }
        Objects.requireNonNull(kind, "kind");
    }

    public enum Kind {
        /** In a shingle of words the other text has too. */
        COMMON,
        /** Only this text says it. */
        OWN,
        /** On a line our adapters append: not compared. */
        SKIPPED
    }
}
