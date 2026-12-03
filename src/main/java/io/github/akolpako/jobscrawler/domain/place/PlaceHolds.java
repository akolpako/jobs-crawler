package io.github.akolpako.jobscrawler.domain.place;

import java.util.ArrayList;
import java.util.List;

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
    public String refusal(String name) {
        List<String> has = new ArrayList<>();
        if (vacancies) {
            has.add("vacancies");
        }
        if (spellings) {
            has.add("spellings");
        }
        if (places) {
            has.add("places in it");
        }
        String used = sources.isEmpty() ? "" : "is used by a location of " + and(sources);
        if (has.isEmpty()) {
            return name + " " + used + ".";
        }
        return name + " cannot be deleted: it has " + and(has) + (used.isEmpty() ? "" : " and " + used) + ".";
    }

    private static String and(List<String> words) {
        if (words.size() == 1) {
            return words.getFirst();
        }
        return String.join(", ", words.subList(0, words.size() - 1)) + " and " + words.getLast();
    }
}
