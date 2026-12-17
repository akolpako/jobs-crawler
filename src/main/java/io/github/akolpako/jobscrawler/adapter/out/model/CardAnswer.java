package io.github.akolpako.jobscrawler.adapter.out.model;

import io.github.akolpako.jobscrawler.application.port.out.evaluation.CardSubmission;
import io.github.akolpako.jobscrawler.domain.evaluation.CardVerdict;
import io.github.akolpako.jobscrawler.domain.evaluation.RuleBreach;
import java.util.List;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * The input of the tool {@code submit_card_check}. Rules given with a verdict other than a rejection are dropped: the
 * verdict is what the model decided, and the rules only back a rejection. A rejection that names no rule is taken as
 * {@code later}, as one whose quotes are not found is.
 */
record CardAnswer(@Nullable List<JsonNode> verdicts) {

    /** The verdicts item by item; a verdict not in shape fails only its own card. */
    AnswerParts<CardSubmission> submissions(JsonMapper json) {
        return AnswerParts.read(
                verdicts,
                AnswerParts.Subject.VACANCY,
                item -> json.treeToValue(item, VerdictJson.class).toSubmission());
    }

    record VerdictJson(
            @Nullable String vacancyId,
            @Nullable String role,
            @Nullable String verdict,
            @Nullable List<FilterAnswer.RuleJson> rules) {

        CardSubmission toSubmission() {
            CardVerdict.Answer answer =
                    ReplyFields.parse(CardVerdict.Answer.class, ReplyFields.required(verdict, "verdict"));
            return new CardSubmission(
                    ReplyFields.required(vacancyId, "vacancyId"),
                    ReplyFields.required(role, "role"),
                    answer == CardVerdict.Answer.REJECT ? rejection() : new CardVerdict(answer, List.of()));
        }

        private CardVerdict rejection() {
            List<FilterAnswer.RuleJson> given = rules;
            List<RuleBreach> breaches = given == null
                    ? List.of()
                    : given.stream()
                            .filter(rule -> !rule.isBlank())
                            .map(rule -> new RuleBreach(
                                    ReplyFields.nonBlank(rule.criterion(), "criterion"),
                                    rule.quote(),
                                    AnswerWords.found(rule.found())))
                            .toList();
            return breaches.isEmpty() ? CardVerdict.LATER : new CardVerdict(CardVerdict.Answer.REJECT, breaches);
        }
    }
}
