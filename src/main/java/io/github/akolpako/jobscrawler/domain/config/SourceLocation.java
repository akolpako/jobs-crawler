package io.github.akolpako.jobscrawler.domain.config;

import io.github.akolpako.jobscrawler.domain.shared.Texts;
import org.jspecify.annotations.Nullable;

/**
 * Where a source searches. The site always gets {@code query}: it is filled with the name of the place once, when
 * the place is chosen, and stays when the place is renamed or merged, so a search never changes unseen.
 *
 * @param query   what goes to the site, trimmed
 * @param placeId the place the location stands for; {@code null} for a location not linked to a place, as every
 *                location written before places were
 */
public record SourceLocation(String query, @Nullable String placeId) {

    public SourceLocation {
        query = Texts.requireNonBlank(query, "locations[].query").strip();
        placeId = Texts.blankToNull(placeId);
    }

    /** A location not linked to a place. */
    public static SourceLocation of(String query) {
        return new SourceLocation(query, null);
    }

    /** This location linked to {@code to} when it is linked to {@code from}; itself otherwise. */
    public SourceLocation relinked(String from, String to) {
        return from.equals(placeId) ? new SourceLocation(query, to) : this;
    }
}
