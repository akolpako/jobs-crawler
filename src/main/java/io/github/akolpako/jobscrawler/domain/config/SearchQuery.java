package io.github.akolpako.jobscrawler.domain.config;

import io.github.akolpako.jobscrawler.domain.shared.Texts;
import org.jspecify.annotations.Nullable;

/**
 * One search a source runs on every collection.
 *
 * @param location {@code null} when the source searches the whole country
 */
public record SearchQuery(String keywords, @Nullable String location) {

    public SearchQuery {
        Texts.requireNonBlank(keywords, "keywords");
    }
}
