package io.github.akolpako.jobscrawler.application.port.out.place;

import java.io.IOException;
import java.io.InputStream;

/** Where the file of a country's towns comes from: the dump of GeoNames. */
public interface TownFileSource {

    /**
     * The zipped GeoNames dump of {@code country} ({@code CH.zip}); the caller closes it.
     *
     * @throws IOException when it cannot be had, with a message for the user
     */
    InputStream open(String country) throws IOException;
}
