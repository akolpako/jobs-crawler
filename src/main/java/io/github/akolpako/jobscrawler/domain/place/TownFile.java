package io.github.akolpako.jobscrawler.domain.place;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * Where the file of a country's towns stands. The server downloads it when the country first appears among the
 * places, again on the next place of the country after a failure or after {@link #REFRESH_AFTER}, and on the user's
 * word. One instance downloads it: the one whose write of {@link State.Loading} wins. A file that lacks what a newer
 * server reads from it is marked outdated and downloaded again at start; its towns stay in use when that fails.
 *
 * @param country the ISO 3166 code of the country
 * @param version {@code null} until stored
 */
public record TownFile(
        String country, State state, @Nullable Long version) {

    /** A download that has not ended by then has stopped with its instance. */
    public static final Duration LEASE = Duration.ofMinutes(15);
    /** GeoNames changes slowly: a file this old is downloaded again when a place of its country asks for it. */
    public static final Duration REFRESH_AFTER = Duration.ofDays(90);

    public TownFile {
        Objects.requireNonNull(country, "country");
        Objects.requireNonNull(state, "state");
    }

    /**
     * A first download of {@code country}, starting now. The moment is kept to the millisecond, as the store keeps
     * it: the end of a download is written only while the stored file is still the one it started.
     */
    public static TownFile loading(String country, Instant now) {
        return new TownFile(country, loadingFrom(now), null);
    }

    /** This file downloaded again, starting now. */
    public TownFile reloading(Instant now) {
        State.Loading fresh = loadingFrom(now);
        return new TownFile(country, new State.Loading(fresh.since(), fresh.until(), outdatedTowns()), version);
    }

    private static State.Loading loadingFrom(Instant now) {
        Instant since = now.truncatedTo(ChronoUnit.MILLIS);
        return new State.Loading(since, since.plus(LEASE), null);
    }

    /**
     * This download once it starts to replace the stored towns: there are none to go back to, even when it stops
     * with its server and a later one fails.
     */
    public TownFile replacing() {
        if (!(state instanceof State.Loading loading)) {
            throw new IllegalStateException("The town file of " + country + " is not downloading");
        }
        return new TownFile(country, new State.Loading(loading.since(), loading.until(), null), version);
    }

    public TownFile ready(Instant at, int count) {
        return new TownFile(country, new State.Ready(at, count, false), version);
    }

    /** A download that ended before the stored towns were touched: outdated towns it was to replace are ready again. */
    public TownFile failed(Instant at, String reason) {
        State.Ready kept = outdatedTowns();
        return kept == null ? broken(at, reason) : new TownFile(country, kept, version);
    }

    /** A download that ended while it replaced the stored towns, so that none of them can be relied on. */
    public TownFile broken(Instant at, String reason) {
        return new TownFile(country, new State.Failed(at, reason), version);
    }

    /** Whether its towns are still the outdated ones, so that they have to be downloaded at start. */
    public boolean outdated() {
        return outdatedTowns() != null;
    }

    private State.@Nullable Ready outdatedTowns() {
        return switch (state) {
            case State.Loading loading -> loading.replaced();
            case State.Ready ready -> ready.outdated() ? ready : null;
            case State.Failed _ -> null;
        };
    }

    /** Whether a download of it runs now. */
    public boolean loading(Instant now) {
        return state instanceof State.Loading loading && now.isBefore(loading.until());
    }

    /** Whether the next place of its country should download it: it failed, stopped or is old. */
    public boolean due(Instant now) {
        return switch (state) {
            case State.Loading loading -> !now.isBefore(loading.until());
            case State.Ready ready ->
                ready.outdated() || !now.isBefore(ready.at().plus(REFRESH_AFTER));
            case State.Failed _ -> true;
        };
    }

    /** As the user sees it: a download that stopped with its instance has failed. */
    public State seen(Instant now) {
        if (state instanceof State.Loading loading && !loading(now)) {
            return new State.Failed(loading.until(), "the download stopped with the server");
        }
        return state;
    }

    /** The file as stored under {@code storedVersion}. For repositories only. */
    public TownFile stored(long storedVersion) {
        return new TownFile(country, state, storedVersion);
    }

    public sealed interface State {

        /**
         * A download started at {@code since}, held until {@code until}.
         *
         * @param replaced the outdated towns it is to replace; {@code null} when there are none to go back to
         */
        record Loading(
                Instant since, Instant until, @Nullable Ready replaced) implements State {

            public Loading {
                Objects.requireNonNull(since, "since");
                Objects.requireNonNull(until, "until");
            }
        }

        /**
         * Downloaded at {@code at}, with {@code count} towns.
         *
         * @param outdated whether the file has to be downloaded again for what it lacks
         */
        record Ready(Instant at, int count, boolean outdated) implements State {

            public Ready {
                Objects.requireNonNull(at, "at");
            }
        }

        /** The download that ended at {@code at} failed for {@code reason}. */
        record Failed(Instant at, String reason) implements State {

            public Failed {
                Objects.requireNonNull(at, "at");
                Objects.requireNonNull(reason, "reason");
            }
        }
    }
}
