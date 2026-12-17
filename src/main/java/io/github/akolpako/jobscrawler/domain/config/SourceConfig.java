package io.github.akolpako.jobscrawler.domain.config;

import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import io.github.akolpako.jobscrawler.domain.shared.Texts;
import io.github.akolpako.jobscrawler.domain.vacancy.SourceRef;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * What to collect from one source and how much. The collector searches each keyword in each location; without
 * locations it searches each keyword without one.
 *
 * @param id        source id, for example {@code jobsch}; the same as {@link SourceRef#source()}
 * @param keywords  what to search for, trimmed, none blank and no two the same ignoring case
 * @param locations where to search, no two with the same query ignoring case; empty to search without a location
 * @param cardCheck whether a model may judge the cards of this source before their texts are downloaded. Off unless
 *                  switched on: it spends money at every collection and sends the cards to the provider
 * @param version   the optimistic lock version of the stored config; {@code null} until it is saved
 */
public record SourceConfig(
        String id,
        boolean enabled,
        List<String> keywords,
        List<SourceLocation> locations,
        SourceLimits limits,
        boolean cardCheck,
        @Nullable Long version) {

    public SourceConfig {
        Texts.requireNonBlank(id, "id");
        keywords = words(keywords, "keywords");
        locations = List.copyOf(Objects.requireNonNull(locations, "locations"));
        words(locations.stream().map(SourceLocation::query).toList(), "locations");
        Objects.requireNonNull(limits, "limits");
    }

    /** A config of a source not stored yet, with the card check off. */
    public static SourceConfig unsaved(
            String id, boolean enabled, List<String> keywords, List<SourceLocation> locations, SourceLimits limits) {
        return new SourceConfig(id, enabled, keywords, locations, limits, false, null);
    }

    /** The searches of one run: each keyword in each location, or each keyword alone when there are no locations. */
    public List<SearchQuery> searches() {
        List<SearchQuery> searches = new ArrayList<>();
        for (String keyword : keywords) {
            if (locations.isEmpty()) {
                searches.add(new SearchQuery(keyword, null));
            } else {
                locations.forEach(location -> searches.add(new SearchQuery(keyword, location.query())));
            }
        }
        return List.copyOf(searches);
    }

    /** This config written over the stored {@code version}. */
    public SourceConfig withVersion(@Nullable Long version) {
        return new SourceConfig(id, enabled, keywords, locations, limits, cardCheck, version);
    }

    /** This config switched on or off. */
    public SourceConfig withEnabled(boolean enabled) {
        return new SourceConfig(id, enabled, keywords, locations, limits, cardCheck, version);
    }

    /** This config with the card check switched on or off. */
    public SourceConfig withCardCheck(boolean cardCheck) {
        return new SourceConfig(id, enabled, keywords, locations, limits, cardCheck, version);
    }

    /** This config with the locations linked to place {@code from} linked to {@code to}; their queries stay. */
    public SourceConfig relinked(String from, String to) {
        List<SourceLocation> moved =
                locations.stream().map(location -> location.relinked(from, to)).toList();
        return new SourceConfig(id, enabled, keywords, moved, limits, cardCheck, version);
    }

    /** Whether a location is linked to place {@code placeId}. */
    public boolean links(String placeId) {
        return locations.stream().anyMatch(location -> placeId.equals(location.placeId()));
    }

    private static List<String> words(List<String> words, String name) {
        Objects.requireNonNull(words, name);
        Set<String> seen = new HashSet<>();
        List<String> trimmed = new ArrayList<>(words.size());
        for (String word : words) {
            Texts.requireNonBlank(word, name + "[]");
            String clean = word.strip();
            if (!seen.add(clean.toLowerCase(Locale.ROOT))) {
                throw new InvalidValueException(ConfigRefusal.REPEATED_ENTRY.with(name, clean));
            }
            trimmed.add(clean);
        }
        return List.copyOf(trimmed);
    }
}
