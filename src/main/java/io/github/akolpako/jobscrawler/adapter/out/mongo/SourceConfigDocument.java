package io.github.akolpako.jobscrawler.adapter.out.mongo;

import io.github.akolpako.jobscrawler.domain.config.SourceConfig;
import io.github.akolpako.jobscrawler.domain.config.SourceLimits;
import io.github.akolpako.jobscrawler.domain.config.SourceLocation;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * One source: each keyword is searched in each location. Documents of the former format with
 * {@code queries[{keywords, location}]} are not read: such a database is cleaned, not migrated.
 *
 * @param keywords  {@code null} only in a document of the former format, which is refused
 * @param locations empty or absent to search each keyword without a location. A location not linked to a place is
 *                  its query as a string, as every location was before places, so an export of a preset is the preset
 *                  again; a linked one is {@code {query, placeId}}
 * @param cardCheck {@code null} in older documents and presets, read as off
 * @param version the optimistic lock version; {@code null} before versioning until the startup sets it, and in a
 *                {@code config} archive
 */
@Document(SourceConfigDocument.COLLECTION)
public record SourceConfigDocument(
        @Id String id,
        boolean enabled,
        @Nullable List<String> keywords,
        @Nullable List<Object> locations,
        LimitsDocument limits,
        @Nullable Boolean cardCheck,
        @Version @Nullable Long version) {

    public static final String COLLECTION = "sources";
    private static final String QUERY = "query";
    private static final String PLACE_ID = "placeId";

    public static SourceConfigDocument from(SourceConfig config) {
        return new SourceConfigDocument(
                config.id(),
                config.enabled(),
                config.keywords(),
                config.locations().stream().map(SourceConfigDocument::location).toList(),
                LimitsDocument.from(config.limits()),
                config.cardCheck(),
                config.version());
    }

    public SourceConfig toDomain() {
        List<String> words = keywords;
        List<Object> places = locations;
        if (words == null) {
            throw new IllegalArgumentException("Source " + id + " has no keywords: sources of the former format"
                    + " with queries[{keywords, location}] are not read");
        }
        List<SourceLocation> where = places == null
                ? List.of()
                : places.stream().map(place -> location(id, place)).toList();
        return new SourceConfig(id, enabled, words, where, limits.toDomain(), Boolean.TRUE.equals(cardCheck), version);
    }

    private static Object location(SourceLocation location) {
        String placeId = location.placeId();
        if (placeId == null) {
            return location.query();
        }
        return new org.bson.Document(QUERY, location.query()).append(PLACE_ID, placeId);
    }

    private static SourceLocation location(String source, Object stored) {
        if (stored instanceof String query) {
            return SourceLocation.of(query);
        }
        if (stored instanceof Map<?, ?> fields && fields.get(QUERY) instanceof String query) {
            return new SourceLocation(query, fields.get(PLACE_ID) instanceof String placeId ? placeId : null);
        }
        throw new IllegalArgumentException(
                "Source " + source + " has a location that is neither a string nor" + " {query, placeId}: " + stored);
    }

    /**
     * The defaults of the limits live here only: they fill fields that documents and presets written before the field
     * existed do not have.
     *
     * @param minIntervalMinutes {@code null} in older documents, read as {@link SourceLimits#DEFAULT_MIN_INTERVAL_MINUTES}
     * @param requestsPerDay     {@code null} in older documents, read as {@link SourceLimits#DEFAULT_REQUESTS_PER_DAY}
     */
    record LimitsDocument(
            int pagesPerQuery,
            int textsPerRun,
            long pauseMs,
            @Nullable Integer minIntervalMinutes,
            @Nullable Integer requestsPerDay) {

        static LimitsDocument from(SourceLimits limits) {
            return new LimitsDocument(
                    limits.pagesPerQuery(),
                    limits.textsPerRun(),
                    limits.pauseMs(),
                    limits.minIntervalMinutes(),
                    limits.requestsPerDay());
        }

        SourceLimits toDomain() {
            Integer interval = minIntervalMinutes;
            Integer perDay = requestsPerDay;
            return new SourceLimits(
                    pagesPerQuery,
                    textsPerRun,
                    pauseMs,
                    interval == null ? SourceLimits.DEFAULT_MIN_INTERVAL_MINUTES : interval,
                    perDay == null ? SourceLimits.DEFAULT_REQUESTS_PER_DAY : perDay);
        }
    }
}
