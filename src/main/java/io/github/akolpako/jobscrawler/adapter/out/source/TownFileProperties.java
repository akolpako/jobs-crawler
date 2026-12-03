package io.github.akolpako.jobscrawler.adapter.out.source;

import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param towns where the file of a country's towns is, with {@code {country}} for its code: a web address or a
 *              Spring resource ({@code classpath:places/{country}.zip})
 */
@ConfigurationProperties("jobs.places")
record TownFileProperties(@Nullable String towns) {

    static final String GEONAMES = "https://download.geonames.org/export/dump/{country}.zip";

    TownFileProperties {
        towns = towns == null || towns.isBlank() ? GEONAMES : towns;
    }

    @Override
    public String towns() {
        return towns == null ? GEONAMES : towns;
    }
}
