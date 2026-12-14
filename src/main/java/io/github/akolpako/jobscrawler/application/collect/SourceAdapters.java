package io.github.akolpako.jobscrawler.application.collect;

import io.github.akolpako.jobscrawler.application.port.out.collect.SourceBadge;
import io.github.akolpako.jobscrawler.application.port.out.collect.VacancySource;
import io.github.akolpako.jobscrawler.domain.shared.Message;
import java.net.URI;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

/**
 * The sites this server has code for, by source id. A source config without an adapter is stored but never
 * collected.
 */
public final class SourceAdapters {

    private final Map<String, VacancySource> byId;

    public SourceAdapters(List<VacancySource> adapters) {
        this.byId = adapters.stream().collect(Collectors.toUnmodifiableMap(VacancySource::id, Function.identity()));
    }

    Optional<VacancySource> find(String source) {
        return Optional.ofNullable(byId.get(source));
    }

    public boolean has(String source) {
        return byId.containsKey(source);
    }

    /** The name the interface gives the source; the id of a source without an adapter, which has no other. */
    public String name(String source) {
        SourceBadge badge = badge(source);
        return badge == null ? source : badge.name();
    }

    /** {@code null} for a source without an adapter. */
    public @Nullable SourceBadge badge(String source) {
        VacancySource adapter = byId.get(source);
        return adapter == null ? null : adapter.badge();
    }

    /** Empty for a source without an adapter, as for one of the whole world. */
    public Set<String> countries(String source) {
        VacancySource adapter = byId.get(source);
        return adapter == null ? Set.of() : adapter.countries();
    }

    /** Empty for a source without an adapter or whose adapter declares none. */
    public Optional<URI> termsUrl(String source) {
        return find(source).flatMap(VacancySource::termsUrl);
    }

    /** Empty for a source without an adapter or whose adapter can search in the location. */
    public Optional<Message> locationRefusal(String source, String location) {
        return find(source).flatMap(adapter -> adapter.locationRefusal(location));
    }

    /** Ordered by source id. */
    public List<VacancySource> all() {
        return byId.values().stream()
                .sorted(Comparator.comparing(VacancySource::id))
                .toList();
    }
}
