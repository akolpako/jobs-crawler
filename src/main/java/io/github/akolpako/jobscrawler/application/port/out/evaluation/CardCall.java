package io.github.akolpako.jobscrawler.application.port.out.evaluation;

import io.github.akolpako.jobscrawler.domain.evaluation.CriteriaVersion;
import io.github.akolpako.jobscrawler.domain.place.CityPlaces;
import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * One call for the verdicts on the cards of vacancies whose text is not downloaded yet.
 *
 * @param guide       how to judge a card
 * @param criteria    the active version; its hard rules and notes are what a card is judged by
 * @param cards       the vacancies to judge, from one to {@value #MAX_CARDS}; their texts are not sent
 * @param located     what the cities of the cards stand for, by vacancy id; a card left out stands for nothing known
 * @param corrections the earlier answers of this call and why each was not taken, oldest first
 * @param timeout     how long the call may take with everything the client does to get an answer
 */
public record CardCall(
        ModelTarget target,
        String guide,
        MainLanguage language,
        CriteriaVersion criteria,
        List<Vacancy> cards,
        Map<String, CityPlaces> located,
        List<ModelCorrection> corrections,
        Duration timeout) {

    /** The most cards of one call: a card is short, and a longer list makes the answer slower to repeat. */
    public static final int MAX_CARDS = 40;

    public CardCall {
        Objects.requireNonNull(target, "target");
        Objects.requireNonNull(guide, "guide");
        Objects.requireNonNull(language, "language");
        Objects.requireNonNull(criteria, "criteria");
        if (!timeout.isPositive()) {
            throw new IllegalArgumentException("A card call needs time: " + timeout);
        }
        cards = List.copyOf(cards);
        if (cards.isEmpty() || cards.size() > MAX_CARDS) {
            throw new IllegalArgumentException("A card call takes 1 to " + MAX_CARDS + " cards, not " + cards.size());
        }
        located = Map.copyOf(located);
        corrections = List.copyOf(corrections);
    }

    /** What the city of a card of this call stands for. */
    public CityPlaces placesOf(Vacancy card) {
        return located.getOrDefault(card.id(), CityPlaces.UNRECOGNISED);
    }
}
