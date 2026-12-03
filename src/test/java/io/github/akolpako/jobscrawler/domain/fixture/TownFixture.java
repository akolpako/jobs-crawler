package io.github.akolpako.jobscrawler.domain.fixture;

import io.github.akolpako.jobscrawler.domain.place.Town;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** A town of a downloaded file: by default Mägenwil in Aargau ({@code CH-AG}), {@value #ID}, 2 100 people. */
public final class TownFixture {

    public static final String ID = "2659836";

    private String id = ID;
    private String name = "Mägenwil";
    private String country = "CH";
    private @Nullable String region = "CH-AG";
    private long population = 2100;
    private List<String> otherNames = List.of();

    private TownFixture() {}

    public static TownFixture create() {
        return new TownFixture();
    }

    public TownFixture withId(String id) {
        this.id = id;
        return this;
    }

    public TownFixture withName(String name) {
        this.name = name;
        return this;
    }

    public TownFixture withCountry(String country) {
        this.country = country;
        return this;
    }

    public TownFixture withRegion(@Nullable String region) {
        this.region = region;
        return this;
    }

    public TownFixture withPopulation(long population) {
        this.population = population;
        return this;
    }

    public TownFixture withOtherNames(String... otherNames) {
        this.otherNames = List.of(otherNames);
        return this;
    }

    public Town build() {
        return new Town(id, name, country, region, population, otherNames);
    }
}
