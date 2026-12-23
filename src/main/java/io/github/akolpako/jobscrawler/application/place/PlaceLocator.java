package io.github.akolpako.jobscrawler.application.place;

import io.github.akolpako.jobscrawler.application.port.in.place.RecordSpellingsUseCase;
import io.github.akolpako.jobscrawler.application.port.out.place.DuplicateAliasException;
import io.github.akolpako.jobscrawler.application.port.out.place.PlaceRepository;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyRepository;
import io.github.akolpako.jobscrawler.application.shared.OptimisticRetry;
import io.github.akolpako.jobscrawler.domain.place.AliasState;
import io.github.akolpako.jobscrawler.domain.place.AliasState.AliasKind;
import io.github.akolpako.jobscrawler.domain.place.CountrySpelling;
import io.github.akolpako.jobscrawler.domain.place.PlaceAlias;
import io.github.akolpako.jobscrawler.domain.place.PlaceKey;
import io.github.akolpako.jobscrawler.domain.place.PlaceKind;
import io.github.akolpako.jobscrawler.domain.shared.Actor;
import io.github.akolpako.jobscrawler.domain.shared.Texts;
import java.time.Clock;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Finds the places of the cities on cards by their spellings, and stores a spelling met for the first time. One the
 * {@linkplain SpellingRecognition directory recognises} gets its place at once; the others wait for the agent. Two
 * instances meeting one new spelling both try to store it; the unique key lets one through, and the other leaves it.
 */
public final class PlaceLocator implements RecordSpellingsUseCase {

    private final PlaceRepository places;
    private final VacancyRepository vacancies;
    private final SpellingRecognition recognition;
    private final Clock clock;

    public PlaceLocator(
            PlaceRepository places, VacancyRepository vacancies, SpellingRecognition recognition, Clock clock) {
        this.places = places;
        this.vacancies = vacancies;
        this.recognition = recognition;
        this.clock = clock;
    }

    /**
     * The places of each key of {@code cities} whose spelling is resolved, new spellings the directory recognises
     * included; other keys are left out, and their new spellings are stored.
     */
    public Map<String, List<String>> locate(Collection<String> cities) {
        Recorded recorded = record(cities);
        Map<String, List<String>> located = new LinkedHashMap<>(recorded.located());
        located.putAll(recognition.recognize(recorded.created()));
        return located;
    }

    /**
     * Gives the stored vacancies of {@code cities} the places their spellings have now, none included, where these
     * are not the ones {@link #locate} found: a mark made between the look and the insert of a vacancy does not reach
     * that vacancy.
     *
     * @param located what {@link #locate} gave for {@code cities}, which the vacancies were stored with
     */
    public void catchUp(Collection<String> cities, Map<String, List<String>> located) {
        Set<String> keys =
                cities.stream().flatMap(city -> PlaceKey.of(city).stream()).collect(Collectors.toSet());
        if (keys.isEmpty()) {
            return;
        }
        for (PlaceAlias alias : places.findAliasesByKeys(keys)) {
            List<String> placeIds = alias.state().placeIds();
            if (!placeIds.equals(located.getOrDefault(alias.key(), List.of()))) {
                vacancies.locate(alias.key(), placeIds);
            }
        }
    }

    @Override
    public int recordSpellings() {
        Recorded recorded = record(vacancies.findCities());
        recorded.located().forEach(vacancies::locate);
        return recorded.created().size();
    }

    /**
     * The vacancies lose their places first, in one update: a server stopped before the spellings are written finds
     * them again at the next start.
     */
    @Override
    public int returnWrongCountries() {
        Map<String, String> countries = places.findAll().stream()
                .filter(place -> place.kind() == PlaceKind.COUNTRY)
                .collect(Collectors.toMap(
                        place -> Objects.requireNonNull(place.id(), "a stored place has an id"),
                        place -> Objects.requireNonNull(place.code(), "a country has a code")));
        List<String> wrong = places.findAliasesByKind(Set.of(AliasKind.RESOLVED)).stream()
                .filter(alias -> wrongCountry(alias, countries))
                .map(PlaceAlias::key)
                .toList();
        if (wrong.isEmpty()) {
            return 0;
        }
        vacancies.clearPlaces(wrong);
        wrong.forEach(key -> OptimisticRetry.call(() -> places.findAlias(key)
                .filter(alias -> wrongCountry(alias, countries))
                .map(alias ->
                        places.updateAlias(alias.marked(new AliasState.Pending(), Actor.SYSTEM, clock.instant())))));
        return wrong.size();
    }

    /** @param countries the codes of the stored countries by their ids */
    private static boolean wrongCountry(PlaceAlias alias, Map<String, String> countries) {
        List<String> placeIds = alias.state().placeIds();
        Set<String> marked =
                placeIds.stream().map(countries::get).filter(Objects::nonNull).collect(Collectors.toSet());
        return alias.by() == Actor.AGENT
                && !marked.isEmpty()
                && CountrySpelling.fit(alias.raw(), marked, countries.keySet().containsAll(placeIds))
                        != CountrySpelling.Fit.NAMED;
    }

    private Recorded record(Collection<String> cities) {
        Map<String, String> rawByKey = new LinkedHashMap<>();
        for (String city : cities) {
            PlaceKey.of(city)
                    .filter(key -> Texts.factOrNull(key) != null)
                    .ifPresent(key -> rawByKey.putIfAbsent(key, city));
        }
        if (rawByKey.isEmpty()) {
            return new Recorded(Map.of(), Map.of());
        }
        Map<String, List<String>> located = new LinkedHashMap<>();
        for (PlaceAlias alias : places.findAliasesByKeys(rawByKey.keySet())) {
            rawByKey.remove(alias.key());
            if (alias.state() instanceof AliasState.Resolved resolved) {
                located.put(alias.key(), resolved.placeIds());
            }
        }
        rawByKey.values().removeIf(raw -> !storeFirst(raw));
        return new Recorded(located, rawByKey);
    }

    /** @return {@code false} when another instance stored the spelling first */
    private boolean storeFirst(String raw) {
        try {
            places.insertAlias(PlaceAlias.first(raw, clock.instant()));
            return true;
        } catch (DuplicateAliasException e) {
            return false;
        }
    }

    /**
     * @param located the places of the resolved spellings by their keys
     * @param created the spellings stored now, as the sites write them, by their keys
     */
    private record Recorded(Map<String, List<String>> located, Map<String, String> created) {}
}
