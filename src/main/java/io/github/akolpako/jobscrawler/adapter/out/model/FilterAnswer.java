package io.github.akolpako.jobscrawler.adapter.out.model;

import io.github.akolpako.jobscrawler.application.port.in.evaluation.FilterSubmission;
import io.github.akolpako.jobscrawler.application.port.in.place.PlaceAnswer;
import io.github.akolpako.jobscrawler.application.port.in.place.SpellingAnswer;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria;
import io.github.akolpako.jobscrawler.domain.evaluation.FilterResult.Verdict;
import io.github.akolpako.jobscrawler.domain.evaluation.FilterVerdict;
import io.github.akolpako.jobscrawler.domain.evaluation.RuleBreach;
import io.github.akolpako.jobscrawler.domain.place.PlaceKind;
import io.github.akolpako.jobscrawler.domain.place.PlaceStep;
import java.util.List;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * The input of the tool {@code submit_filter}, in the shape of the input of {@code evaluation_submit_filter} without
 * the batch id. A fault of content goes back to the model to correct; one of form is put right ({@link AnswerWords}).
 */
record FilterAnswer(
        @Nullable List<JsonNode> verdicts, @Nullable List<JsonNode> places) {

    /** The verdicts item by item; a verdict not in shape fails only its own vacancy. */
    AnswerParts<FilterSubmission> submissions(JsonMapper json, Criteria criteria) {
        return AnswerParts.read(
                verdicts,
                AnswerParts.Subject.VACANCY,
                item -> json.treeToValue(item, VerdictJson.class).toSubmission(criteria));
    }

    /** The answers on places item by item; one not in shape fails only its own place. */
    AnswerParts<SpellingAnswer> answers(JsonMapper json) {
        return AnswerParts.read(
                places,
                AnswerParts.Subject.PLACE,
                item -> json.treeToValue(item, PlaceJson.class).toAnswer());
    }

    record VerdictJson(
            @Nullable String vacancyId,
            @Nullable String role,
            @Nullable String verdict,
            @Nullable List<RuleJson> rules,
            @Nullable List<String> marks,
            @Nullable String other) {

        FilterSubmission toSubmission(Criteria criteria) {
            String id = required(vacancyId, "vacancyId");
            return new FilterSubmission(
                    id,
                    required(role, "role"),
                    new FilterVerdict(
                            parse(Verdict.class, required(verdict, "verdict")),
                            breaches(),
                            AnswerWords.marks(id, marks, other, criteria)));
        }

        private List<RuleBreach> breaches() {
            List<RuleJson> given = rules;
            return given == null
                    ? List.of()
                    : given.stream()
                            .filter(rule -> !rule.isBlank())
                            .map(rule -> new RuleBreach(
                                    nonBlank(rule.criterion(), "criterion"),
                                    rule.quote(),
                                    AnswerWords.found(rule.found())))
                            .toList();
        }
    }

    record RuleJson(
            @Nullable String criterion,
            @Nullable String quote,
            @Nullable String found) {

        boolean isBlank() {
            return ReplyFields.allBlank(criterion, quote, found);
        }
    }

    record PlaceJson(
            @Nullable String key,
            @Nullable List<List<StepJson>> paths,
            @Nullable Boolean remote,
            @Nullable Boolean unsure,
            @Nullable Boolean ambiguous) {

        SpellingAnswer toAnswer() {
            String spelling = required(key, "key");
            List<List<StepJson>> given = paths;
            boolean located = given != null && !given.isEmpty();
            long answers = Stream.of(
                            located,
                            Boolean.TRUE.equals(remote),
                            Boolean.TRUE.equals(unsure),
                            Boolean.TRUE.equals(ambiguous))
                    .filter(Boolean::booleanValue)
                    .count();
            if (answers != 1) {
                throw new MalformedReplyException("give exactly one of paths, remote, unsure or ambiguous");
            }
            return new SpellingAnswer(spelling, answer(given));
        }

        private PlaceAnswer.OfAgent answer(@Nullable List<List<StepJson>> given) {
            if (given != null && !given.isEmpty()) {
                return new PlaceAnswer.Located(given.stream()
                        .map(path -> path.stream().map(StepJson::toStep).toList())
                        .toList());
            }
            if (Boolean.TRUE.equals(remote)) {
                return new PlaceAnswer.Remote();
            }
            return Boolean.TRUE.equals(unsure) ? new PlaceAnswer.Unsure() : new PlaceAnswer.Ambiguous();
        }
    }

    record StepJson(
            @Nullable String id,
            @Nullable String kind,
            @Nullable String code,
            @Nullable String name) {

        PlaceStep toStep() {
            String kindKey = kind;
            return new PlaceStep(id, kindKey == null ? null : parse(PlaceKind.class, kindKey), code, name);
        }
    }

    private static String required(@Nullable String value, String field) {
        return ReplyFields.required(value, field);
    }

    private static String nonBlank(@Nullable String value, String field) {
        return ReplyFields.nonBlank(value, field);
    }

    private static <E extends Enum<E>> E parse(Class<E> type, String key) {
        return ReplyFields.parse(type, key);
    }
}
