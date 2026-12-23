package io.github.akolpako.jobscrawler.application.fake;

import io.github.akolpako.jobscrawler.application.port.out.place.TownFileSource;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;

/** GeoNames that answers for no country. */
public final class UnreachableTownFileSource implements TownFileSource {

    @Override
    public InputStream open(String country) throws IOException {
        throw new FileNotFoundException("download.geonames.org did not answer");
    }
}
