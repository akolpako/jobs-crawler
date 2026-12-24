package io.github.akolpako.jobscrawler.application.place;

import io.github.akolpako.jobscrawler.application.port.in.place.TownFilesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.place.UnknownPlaceException;
import io.github.akolpako.jobscrawler.application.port.out.place.PlaceRepository;
import io.github.akolpako.jobscrawler.application.port.out.place.TownFileSource;
import io.github.akolpako.jobscrawler.application.port.out.place.TownRepository;
import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.application.shared.OptimisticRetry;
import io.github.akolpako.jobscrawler.domain.place.GeoNamesTowns;
import io.github.akolpako.jobscrawler.domain.place.Place;
import io.github.akolpako.jobscrawler.domain.place.PlaceKind;
import io.github.akolpako.jobscrawler.domain.place.PlaceRefusal;
import io.github.akolpako.jobscrawler.domain.place.TownFile;
import io.github.akolpako.jobscrawler.domain.shared.Actor;
import io.github.akolpako.jobscrawler.domain.shared.IllegalTransitionException;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.io.IOException;
import java.io.InputStream;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Downloads the files of the stored countries' towns in the background: by itself only for the user's countries, for
 * another country only on the user's own act. A download is claimed by writing the file
 * as loading with its version: of two instances one wins and downloads, the other leaves it. The towns of the
 * country are replaced and the file is marked ready, or failed with the reason; outdated towns that the download
 * did not reach stay ready.
 */
public final class TownFileService implements TownFilesUseCase {

    private static final int BATCH = 1000;
    private static final Logger log = LoggerFactory.getLogger(TownFileService.class);

    private final UserCountries userCountries;
    private final PlaceRepository places;
    private final TownRepository towns;
    private final TownFileSource source;
    private final Executor executor;
    private final Clock clock;

    public TownFileService(
            UserCountries userCountries, TownRepository towns, TownFileSource source, Executor executor, Clock clock) {
        this.userCountries = userCountries;
        this.places = userCountries.places();
        this.towns = towns;
        this.source = source;
        this.executor = executor;
        this.clock = clock;
    }

    @Override
    public void download(String placeId) {
        Place place = places.findById(placeId).orElseThrow(() -> new UnknownPlaceException(placeId));
        if (place.kind() != PlaceKind.COUNTRY) {
            throw new InvalidValueException(PlaceRefusal.NOT_COUNTRY_TOWNS.with(place.name()));
        }
        String country = Objects.requireNonNull(place.code(), "a country has a code");
        Instant now = clock.instant();
        Optional<TownFile> file = towns.findFile(country);
        if (file.isPresent() && file.get().loading(now)) {
            throw new IllegalTransitionException(PlaceRefusal.TOWNS_DOWNLOADING.with(place.name()));
        }
        claim(country, file, now).ifPresentOrElse(this::start, () -> {
            throw new IllegalTransitionException(PlaceRefusal.TOWNS_DOWNLOADING.with(place.name()));
        });
    }

    @Override
    public void requestMissing() {
        Set<String> upToDate = countriesOfFiles(file -> !file.outdated());
        requestOfUser(upToDate);
    }

    @Override
    public void requestAbsent() {
        requestOfUser(countriesOfFiles(file -> true));
    }

    private Set<String> countriesOfFiles(Predicate<TownFile> counted) {
        return towns.findFiles().stream().filter(counted).map(TownFile::country).collect(Collectors.toSet());
    }

    private void requestOfUser(Set<String> except) {
        Set<String> ofUser = userCountries.codes();
        places.findAll().stream()
                .filter(place -> place.kind() == PlaceKind.COUNTRY)
                .map(place -> Objects.requireNonNull(place.code(), "a country has a code"))
                .filter(country -> ofUser.contains(country) && !except.contains(country))
                .forEach(this::requestIfDue);
    }

    /**
     * Takes note that {@code by} stored new places in {@code countries}. A place of the user's own asks for the towns
     * of its country whichever it is; one of the server or of an agent only for those of a country of the user's.
     */
    void placesStored(Set<String> countries, Actor by) {
        if (countries.isEmpty()) {
            return;
        }
        Set<String> wanted = new LinkedHashSet<>(countries);
        if (by != Actor.USER) {
            wanted.retainAll(userCountries.codes());
        }
        wanted.forEach(this::requestIfDue);
    }

    /** Downloads the file of {@code country} when it has none, or it failed, stopped, is old or outdated. */
    private void requestIfDue(String country) {
        Instant now = clock.instant();
        Optional<TownFile> file = towns.findFile(country);
        if (file.isPresent() && !file.get().due(now)) {
            return;
        }
        claim(country, file, now).ifPresent(this::start);
    }

    TownRepository repository() {
        return towns;
    }

    /** Removes the file of a country with its towns, with the country. */
    void forget(String country) {
        towns.deleteFile(country);
    }

    /** @return empty when another instance claimed it first */
    private Optional<TownFile> claim(String country, Optional<TownFile> file, Instant now) {
        try {
            return Optional.of(
                    file.isPresent()
                            ? towns.updateFile(file.get().reloading(now))
                            : towns.insertFile(TownFile.loading(country, now)));
        } catch (ConcurrentUpdateException e) {
            return Optional.empty();
        }
    }

    private void start(TownFile claimed) {
        try {
            executor.execute(() -> load(claimed));
        } catch (RejectedExecutionException e) {
            end(claimed, claimed.failed(clock.instant(), "the server was too busy to download it"));
        }
    }

    private void load(TownFile claimed) {
        String country = claimed.country();
        TownFile current = claimed;
        TownFile ended;
        boolean replacing = false;
        try (InputStream in = source.open(country)) {
            if (claimed.outdated()) {
                Optional<TownFile> written = dropFallback(claimed);
                if (written.isEmpty()) {
                    return;
                }
                current = written.get();
            }
            replacing = true;
            towns.deleteTowns(country);
            int count = GeoNamesTowns.read(in, BATCH, towns::insertTowns);
            ended = current.ready(clock.instant(), count);
        } catch (IOException | RuntimeException e) {
            log.warn("The towns of {} were not downloaded: {}", country, reason(e));
            ended = replacing ? current.broken(clock.instant(), reason(e)) : current.failed(clock.instant(), reason(e));
        }
        end(current, ended);
    }

    /** @return empty when another instance took the file over, so that the towns are its to replace */
    private Optional<TownFile> dropFallback(TownFile claimed) {
        try {
            return Optional.of(towns.updateFile(claimed.replacing()));
        } catch (ConcurrentUpdateException e) {
            return Optional.empty();
        }
    }

    /** Writes the end of a download, unless another one took the file over meanwhile. */
    private void end(TownFile claimed, TownFile ended) {
        OptimisticRetry.run(() -> towns.findFile(claimed.country())
                .filter(stored -> stored.state().equals(claimed.state()))
                .ifPresent(
                        stored -> towns.updateFile(new TownFile(stored.country(), ended.state(), stored.version()))));
    }

    private static String reason(Exception e) {
        String message = e.getMessage();
        return message == null || message.isBlank() ? e.getClass().getSimpleName() : message;
    }
}
