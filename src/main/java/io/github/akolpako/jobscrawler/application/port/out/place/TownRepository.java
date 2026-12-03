package io.github.akolpako.jobscrawler.application.port.out.place;

import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.domain.place.Town;
import io.github.akolpako.jobscrawler.domain.place.TownFile;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * Stores the towns of the countries whose files the server downloaded, and where each file stands. A file is
 * written with its version, so that of two instances one downloads it.
 */
public interface TownRepository {

    Optional<TownFile> findFile(String country);

    List<TownFile> findFiles();

    /**
     * Stores the file of a country met for the first time.
     *
     * @throws ConcurrentUpdateException when the country has a file stored already
     */
    TownFile insertFile(TownFile file);

    /**
     * Replaces a stored file.
     *
     * @throws IllegalArgumentException  when the file has no version
     * @throws ConcurrentUpdateException when the stored file has another version or is gone
     */
    TownFile updateFile(TownFile file);

    /** Removes the file of a country with its towns. */
    void deleteFile(String country);

    /** Removes the towns of a country, before a new file brings them again. */
    void deleteTowns(String country);

    void insertTowns(List<Town> towns);

    /** The towns of {@code countries} one of whose names starts with the key {@code prefix}, larger first. */
    List<Town> findTownsStartingWith(Collection<String> countries, String prefix, int limit);

    long countTownsStartingWith(Collection<String> countries, String prefix);

    /** The towns of {@code country} one of whose names has the key {@code key}, larger first. */
    List<Town> findTownsNamed(String country, String key);
}
