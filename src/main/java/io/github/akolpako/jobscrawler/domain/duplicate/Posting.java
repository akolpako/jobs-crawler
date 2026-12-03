package io.github.akolpako.jobscrawler.domain.duplicate;

import io.github.akolpako.jobscrawler.domain.place.PlaceSide;
import java.util.Objects;
import java.util.Set;

/**
 * One vacancy of a pair as the check for duplicates reads it ({@link PostingReader}).
 *
 * @param title      the words of its title without gender marks and workload
 * @param levels     those of the title words that say a level
 * @param text       its text without the lines our adapters append
 * @param references the reference numbers its text gives, in upper case without separators
 */
public record Posting(
        Set<String> title, Set<String> levels, ComparedText text, Set<String> references, PlaceSide place) {

    public Posting {
        title = Set.copyOf(title);
        levels = Set.copyOf(levels);
        Objects.requireNonNull(text, "text");
        references = Set.copyOf(references);
        Objects.requireNonNull(place, "place");
    }
}
