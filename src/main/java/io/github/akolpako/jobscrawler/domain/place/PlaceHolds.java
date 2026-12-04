package io.github.akolpako.jobscrawler.domain.place;

import io.github.akolpako.jobscrawler.domain.shared.Message;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * What keeps a place from being deleted. Said in words, never in numbers.
 *
 * @param vacancies whether vacancies stand in it
 * @param spellings whether spellings of the sites are marked with it
 * @param places    whether places stand in it
 * @param sources   the names of the sources with a location linked to it
 */
public record PlaceHolds(boolean vacancies, boolean spellings, boolean places, List<String> sources) {

    public PlaceHolds {
        sources = List.copyOf(sources);
    }

    public boolean free() {
        return !vacancies && !spellings && !places && sources.isEmpty();
    }

    /** What holds both this and {@code other}: a city and its region are deleted together. */
    public PlaceHolds and(PlaceHolds other) {
        List<String> both = new ArrayList<>(sources);
        other.sources().stream().filter(source -> !both.contains(source)).forEach(both::add);
        return new PlaceHolds(
                vacancies || other.vacancies(), spellings || other.spellings(), places || other.places(), both);
    }

    /**
     * Why place {@code name} cannot be deleted: "Zürich cannot be deleted: it has vacancies, spellings and places in
     * it and is used by a location of LinkedIn.", or "Switzerland is used by a location of LinkedIn.".
     */
    public Message refusal(String name) {
        List<Object> has = new ArrayList<>();
        if (vacancies) {
            has.add(PlaceRefusal.HAS_VACANCIES.with());
        }
        if (spellings) {
            has.add(PlaceRefusal.HAS_SPELLINGS.with());
        }
        if (places) {
            has.add(PlaceRefusal.HAS_PLACES.with());
        }
        if (has.isEmpty()) {
            return PlaceRefusal.USED.with(name, and(sources));
        }
        if (sources.isEmpty()) {
            return PlaceRefusal.HOLDS.with(name, and(has));
        }
        return PlaceRefusal.HOLDS_USED.with(name, and(has), and(sources));
    }

    private static Object and(List<?> words) {
        return switch (words.size()) {
            case 1 -> words.getFirst();
            case 2 -> PlaceRefusal.LIST_TWO.with(words.getFirst(), words.getLast());
            case 3 -> PlaceRefusal.LIST_THREE.with(words.getFirst(), words.get(1), words.getLast());
            default ->
                PlaceRefusal.LIST_THREE.with(
                        words.subList(0, words.size() - 2).stream()
                                .map(String.class::cast)
                                .collect(Collectors.joining(", ")),
                        words.get(words.size() - 2),
                        words.getLast());
        };
    }
}
