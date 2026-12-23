package io.github.akolpako.jobscrawler.domain.vacancy;

import io.github.akolpako.jobscrawler.domain.evaluation.CardVerdict;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria;
import io.github.akolpako.jobscrawler.domain.evaluation.Quotes;
import io.github.akolpako.jobscrawler.domain.evaluation.RuleBreach;
import io.github.akolpako.jobscrawler.domain.place.CityPlaces;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

/**
 * The server's check of a model's verdict on a card. A card has no text, so a rejection stands only on what the card
 * shows: a rule counts when it is a rejecting hard rule of the criteria and its quote is in the role, the company, the
 * city, the workplace or the employment type of the card. The languages a site lists are its own guess, so no quote
 * counts there, nor in a city whose spelling gets no place. A rejection with no rule left waits for the text instead of losing the vacancy.
 */
public final class CardCheck {

    private CardCheck() {}

    /**
     * The verdict as the server takes it.
     *
     * @param role the role the model gave back, which tells that the verdict was written for this card
     * @param places what the city of the card stands for
     * @throws InvalidValueException when {@code role} is not the role of the card
     */
    public static CardVerdict checked(
            Vacancy card, String role, CardVerdict verdict, Criteria criteria, CityPlaces places) {
        card.requireRole(role);
        if (verdict.answer() != CardVerdict.Answer.REJECT) {
            return verdict;
        }
        List<RuleBreach> shown = verdict.rules().stream()
                .filter(rule -> criteria.hardRule(rule.criterion())
                        .filter(Criteria.HardRule::rejects)
                        .isPresent())
                .filter(rule -> shows(card, rule.quote(), places))
                .toList();
        return shown.isEmpty() ? CardVerdict.LATER : new CardVerdict(CardVerdict.Answer.REJECT, shown);
    }

    /** Whether {@code quote} is in what the card shows, see the class. */
    static boolean shows(Vacancy card, @Nullable String quote, CityPlaces places) {
        Attrs attrs = card.attrs();
        return quote != null
                && Stream.of(
                                card.role(),
                                card.company(),
                                places.judgedCity(card.city()),
                                attrs.workplace(),
                                attrs.employmentType())
                        .filter(Objects::nonNull)
                        .anyMatch(field -> Quotes.foundIn(quote, field));
    }
}
