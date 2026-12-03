package io.github.akolpako.jobscrawler.application.port.out.collect;

import io.github.akolpako.jobscrawler.domain.vacancy.VacancyCard;
import java.util.List;

/**
 * One page of a source's search results.
 *
 * @param last {@code true} when no page follows this one
 */
public record SearchPage(List<VacancyCard> cards, boolean last) {

    public SearchPage {
        cards = List.copyOf(cards);
    }
}
