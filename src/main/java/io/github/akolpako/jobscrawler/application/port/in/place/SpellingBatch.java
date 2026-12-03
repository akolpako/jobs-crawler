package io.github.akolpako.jobscrawler.application.port.in.place;

import io.github.akolpako.jobscrawler.domain.place.Place;
import java.util.List;

/**
 * The spellings a batch of the filter agent marks, with the places the agent looks among first, so that
 * {@code Genf} becomes a spelling of the stored {@code Genève} rather than a second city.
 *
 * @param spellings the most named first
 * @param known     the stored places of the countries the spellings name, or of the sources' locations when a
 *                  spelling names none; every stored place when neither leads to a stored country; empty without
 *                  spellings
 */
public record SpellingBatch(List<SpellingTask> spellings, List<Place> known) {

    public static final SpellingBatch NONE = new SpellingBatch(List.of(), List.of());

    public SpellingBatch {
        spellings = List.copyOf(spellings);
        known = List.copyOf(known);
    }
}
