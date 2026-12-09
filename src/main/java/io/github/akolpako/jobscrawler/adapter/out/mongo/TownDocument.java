package io.github.akolpako.jobscrawler.adapter.out.mongo;

import io.github.akolpako.jobscrawler.domain.place.Town;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * A town of a downloaded file of a country. Written once by the download and never changed, so it has no version.
 *
 * @param id     the GeoNames id
 * @param keys   the keys of all its names ({@link Town#keys()}), searched by their beginning
 * @param region absent when the region is not known
 */
@Document(TownDocument.COLLECTION)
public record TownDocument(
        @Id String id,
        String country,
        String name,
        List<String> otherNames,
        List<String> keys,
        @Nullable String region,
        long population) {

    public static final String COLLECTION = "towns";

    public static TownDocument from(Town town) {
        return new TownDocument(
                town.id(),
                town.country(),
                town.name(),
                town.otherNames(),
                town.keys(),
                town.region(),
                town.population());
    }

    public Town toDomain() {
        return new Town(id, name, country, region, population, otherNames == null ? List.of() : otherNames);
    }
}
