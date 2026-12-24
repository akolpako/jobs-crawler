package io.github.akolpako.jobscrawler.domain.fixture;

import io.github.akolpako.jobscrawler.application.port.in.place.PlaceCandidate;
import io.github.akolpako.jobscrawler.domain.place.PlaceStep;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * A candidate of a spelling: by default the {@link #town()} Mägenwil in Aargau with 2 100 people, or the
 * {@link #region()} Aargau. Its path is made of its fields, unless {@link #stored(String)} gives it a known place.
 */
public final class PlaceCandidateFixture {

    private final boolean isTown;
    private String name;
    private String country = "CH";
    private @Nullable String regionCode = "CH-AG";
    private @Nullable String regionName = "Aargau";
    private @Nullable Long population;
    private @Nullable String storedId;

    private PlaceCandidateFixture(boolean isTown, String name, @Nullable Long population) {
        this.isTown = isTown;
        this.name = name;
        this.population = population;
    }

    public static PlaceCandidateFixture town() {
        return new PlaceCandidateFixture(true, "Mägenwil", 2100L);
    }

    public static PlaceCandidateFixture region() {
        return new PlaceCandidateFixture(false, "Aargau", null);
    }

    public PlaceCandidateFixture withName(String name) {
        this.name = name;
        return this;
    }

    public PlaceCandidateFixture withCountry(String country) {
        this.country = country;
        return this;
    }

    public PlaceCandidateFixture withRegion(String code, String name) {
        this.regionCode = code;
        this.regionName = name;
        return this;
    }

    public PlaceCandidateFixture withoutRegion() {
        this.regionCode = null;
        this.regionName = null;
        return this;
    }

    public PlaceCandidateFixture withPopulation(@Nullable Long population) {
        this.population = population;
        return this;
    }

    public PlaceCandidateFixture stored(String placeId) {
        this.storedId = placeId;
        return this;
    }

    public PlaceCandidate build() {
        return new PlaceCandidate(name, isTown ? regionName : null, country, population, path());
    }

    private List<PlaceStep> path() {
        if (storedId != null) {
            return List.of(PlaceStep.known(storedId));
        }
        List<PlaceStep> path = new ArrayList<>(List.of(PlaceStep.country(country)));
        if (regionCode != null && regionName != null) {
            path.add(PlaceStep.region(regionCode, regionName));
        }
        if (isTown) {
            path.add(PlaceStep.city(name));
        }
        return path;
    }
}
