package io.github.akolpako.jobscrawler.application.place;

import java.util.Map;

/**
 * The names of the sources as their adapters give them ({@code LinkedIn} for {@code linkedin}); a source without an
 * adapter is called by its id.
 */
public record SourceNames(Map<String, String> byId) {

    public SourceNames {
        byId = Map.copyOf(byId);
    }

    public String of(String source) {
        return byId.getOrDefault(source, source);
    }
}
