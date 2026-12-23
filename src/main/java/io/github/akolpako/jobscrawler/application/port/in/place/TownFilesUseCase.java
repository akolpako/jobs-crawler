package io.github.akolpako.jobscrawler.application.port.in.place;

import io.github.akolpako.jobscrawler.domain.shared.IllegalTransitionException;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;

/** The files of the towns of the stored countries, downloaded from GeoNames in the background. */
public interface TownFilesUseCase {

    /**
     * Downloads the file of a country's towns again, on the user's word.
     *
     * @throws UnknownPlaceException       when no place has {@code placeId}
     * @throws InvalidValueException       when the place is not a country
     * @throws IllegalTransitionException  when the file is downloading already
     */
    void download(String placeId);

    /**
     * Downloads the files of the stored countries that have none (stored before the server knew towns) or an
     * outdated one.
     */
    void requestMissing();
}
