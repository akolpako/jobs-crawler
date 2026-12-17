package io.github.akolpako.jobscrawler.domain.vacancy;

import io.github.akolpako.jobscrawler.domain.evaluation.CardVerdict;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria;
import io.github.akolpako.jobscrawler.domain.evaluation.Quotes;
import io.github.akolpako.jobscrawler.domain.evaluation.RuleBreach;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

/**
 * The server's check of a model's verdict on a card. A card has no text, so a rejection stands only on what the card
 * shows: a rule counts when it is a rejecting hard rule of the criteria and its quote is in the role, the company, the
 * city or a fact of the card. A rejection with no rule left waits for the text instead of losing the vacancy.
 */
public final class CardCheck {

    private CardCheck() {}

    /**
     * The verdict as the server takes it.
     *
     * @param role the role the model gave back, which tells that the verdict was written for this card
     * @throws InvalidValueException when {@code role} is not the role of the card
     */
    public static CardVerdict checked(Vacancy card, String role, CardVerdict verdict, Criteria criteria) {
        card.requireRole(role);
        if (verdict.answer() != CardVerdict.Answer.REJECT) {
            return verdict;
        }
        List<String> fields = fields(card);
        List<RuleBreach> shown = verdict.rules().stream()
                .filter(rule -> criteria.hardRule(rule.criterion())
                        .filter(Criteria.HardRule::rejects)
                        .isPresent())
                .filter(rule -> quoted(rule.quote(), fields))
                .toList();
        return shown.isEmpty() ? CardVerdict.LATER : new CardVerdict(CardVerdict.Answer.REJECT, shown);
    }

    private static boolean quoted(@Nullable String quote, List<String> fields) {
        return quote != null && fields.stream().anyMatch(field -> Quotes.foundIn(quote, field));
    }

    private static List<String> fields(Vacancy card) {
        Attrs attrs = card.attrs();
        return Stream.of(
                        card.role(),
                        card.company(),
                        card.city(),
                        attrs.language(),
                        attrs.workplace(),
                        attrs.employmentType())
                .filter(Objects::nonNull)
                .toList();
    }
}
