package io.github.akolpako.jobscrawler.application.fake;

import io.github.akolpako.jobscrawler.application.port.out.place.TownFileSource;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * The saved files of {@code src/test/resources/places/towns} ({@code CH.zip}: the populated places of Switzerland, {@code ES.zip}: the
 * towns of Spain);
 * a country without one fails as GeoNames does when it does not answer.
 */
public final class FakeTownFileSource implements TownFileSource {

    private final List<String> requested = new ArrayList<>();

    /** The countries whose file was asked for, in this order. */
    public List<String> requested() {
        return List.copyOf(requested);
    }

    @Override
    public InputStream open(String country) throws IOException {
        requested.add(country);
        String resource = "/places/towns/" + country + ".zip";
        InputStream file = FakeTownFileSource.class.getResourceAsStream(resource);
        if (file == null) {
            throw new FileNotFoundException("download.geonames.org did not answer");
        }
        return file;
    }
}
