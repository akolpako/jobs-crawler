package io.github.akolpako.jobscrawler.application.port.out.evaluation;

import io.github.akolpako.jobscrawler.domain.evaluation.CriteriaVersion;
import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import java.util.List;
import java.util.Objects;

/**
 * One call for the verdicts on the cards of vacancies whose text is not downloaded yet.
 *
 * @param guide       how to judge a card
 * @param criteria    the active version; its hard rules and notes are what a card is judged by
 * @param cards       the vacancies to judge, from one to {@value #MAX_CARDS}; their texts are not sent
 * @param corrections the earlier answers of this call and why each was not taken, oldest first
 */
public record CardCall(
        ModelTarget target,
        String guide,
        MainLanguage language,
        CriteriaVersion criteria,
        List<Vacancy> cards,
        List<ModelCorrection> corrections) {

    /** The most cards of one call: a card is short, and a longer list makes the answer slower to repeat. */
    public static final int MAX_CARDS = 40;

    public CardCall {
        Objects.requireNonNull(target, "target");
        Objects.requireNonNull(guide, "guide");
        Objects.requireNonNull(language, "language");
        Objects.requireNonNull(criteria, "criteria");
        cards = List.copyOf(cards);
        if (cards.isEmpty() || cards.size() > MAX_CARDS) {
            throw new IllegalArgumentException("A card call takes 1 to " + MAX_CARDS + " cards, not " + cards.size());
        }
        corrections = List.copyOf(corrections);
    }
}
