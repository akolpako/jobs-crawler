package io.github.akolpako.jobscrawler.domain.config;

import java.util.Objects;

/**
 * What one fail word dropped. Only titles with a pass word count: a title without one is dropped whatever its fail
 * words.
 *
 * @param rejected the titles with a pass word and no override that have this word
 * @param sole     of those, the titles that have no other fail word: they would pass without this one
 */
public record FailWordUse(String word, int rejected, int sole) {

    public FailWordUse {
        Objects.requireNonNull(word, "word");
    }
}
