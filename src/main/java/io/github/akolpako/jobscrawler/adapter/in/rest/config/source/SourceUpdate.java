package io.github.akolpako.jobscrawler.adapter.in.rest.config.source;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.Requests;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.RestRefusal;
import io.github.akolpako.jobscrawler.domain.config.SourceConfig;
import io.github.akolpako.jobscrawler.domain.config.SourceLocation;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;

/**
 * A change to a source config. The id comes from the URL; an {@code id} field in the body is ignored, and so are
 * the fields the server works out. Fields are {@code @Nullable} because a request body may omit them;
 * {@link #toDomain(String)} rejects a missing one.
 *
 * @param cardCheck {@code null} keeps the stored value, so a client that does not know the field cannot switch it
 * @param version   the version read; a save with an older one is refused with 409
 */
record SourceUpdate(
        @Nullable Boolean enabled,
        @Nullable List<@Nullable String> keywords,
        @Nullable List<@Nullable SourceLocationUpdate> locations,
        @Nullable SourceLimitsUpdate limits,
        @Nullable Boolean cardCheck,
        @Nullable Long version) {

    /**
     * {@code atPlace} names a location of a place just chosen, sent without a query; {@code storedCardCheck} is asked
     * only when the body has no {@code cardCheck}.
     */
    SourceConfig toDomain(String id, Function<String, SourceLocation> atPlace, BooleanSupplier storedCardCheck) {
        boolean on = Requests.required(enabled, "enabled");
        List<@Nullable String> words = Requests.required(keywords, "keywords");
        List<@Nullable SourceLocationUpdate> places = Requests.required(locations, "locations");
        SourceLimitsUpdate budget = Requests.required(limits, "limits");
        long read = Requests.required(version, "version");
        Boolean sent = cardCheck;
        boolean checksCards = sent == null ? storedCardCheck.getAsBoolean() : sent;
        return Requests.build(
                RestRefusal.INVALID_SOURCE,
                () -> new SourceConfig(
                        id,
                        on,
                        words.stream()
                                .map(word -> Requests.required(word, "keywords[]"))
                                .toList(),
                        places.stream()
                                .map(place ->
                                        Requests.required(place, "locations[]").toDomain(atPlace))
                                .toList(),
                        budget.toDomain(),
                        checksCards,
                        read));
    }
}
