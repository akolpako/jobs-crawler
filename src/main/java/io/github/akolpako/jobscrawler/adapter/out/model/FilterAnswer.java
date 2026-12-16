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
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

/**
 * The input of the tool {@code submit_filter}, in the shape of the input of {@code evaluation_submit_filter} without
 * the batch id. Turned into submissions it is checked as the agent's are; what fails goes back to the model
 * to correct.
 */
record FilterAnswer(
        @Nullable List<VerdictJson> verdicts, @Nullable List<PlaceJson> places) {

    /** The verdicts item by item; a verdict not in shape fails only its own vacancy. */
    AnswerParts<FilterSubmission> submissions() {
        List<VerdictJson> given = verdicts;
        return AnswerParts.read(
                given == null ? List.of() : given,
                verdict -> required(verdict.vacancyId(), "vacancyId"),
                VerdictJson::toSubmission);
    }

    List<SpellingAnswer> answers() {
        List<PlaceJson> given = places;
        return given == null
                ? List.of()
                : given.stream().map(PlaceJson::toAnswer).toList();
    }

    record VerdictJson(
            @Nullable String vacancyId,
            @Nullable String role,
            @Nullable String verdict,
            @Nullable List<RuleJson> rules,
            @Nullable List<String> marks,
            @Nullable String other) {

        FilterSubmission toSubmission() {
            String id = required(vacancyId, "vacancyId");
            try {
                return new FilterSubmission(
                        id,
                        required(role, "role"),
                        new FilterVerdict(
                                parse(Verdict.class, required(verdict, "verdict")), breaches(), givenMarks()));
            } catch (InvalidValueException | MalformedReplyException e) {
                throw new MalformedReplyException("Vacancy " + id + ": " + e.getMessage());
            }
        }

        private List<RuleBreach> breaches() {
            List<RuleJson> given = rules;
            return given == null
                    ? List.of()
                    : given.stream()
                            .filter(rule -> !rule.isBlank())
                            .map(rule ->
                                    new RuleBreach(nonBlank(rule.criterion(), "criterion"), rule.quote(), rule.found()))
                            .toList();
        }

        private List<Criteria.Mark> givenMarks() {
            List<Criteria.Mark> all = new ArrayList<>();
            List<String> keys = marks;
            if (keys != null) {
                keys.stream()
                        .filter(key -> !Criteria.OTHER.equals(key))
                        .forEach(key -> all.add(Criteria.Mark.of(nonBlank(key, "marks"))));
            }
            String own = other;
            if (own != null && !own.isBlank()) {
                all.add(Criteria.Mark.other(own));
            }
            return all;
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
                throw new MalformedReplyException(
                        "Place " + spelling + ": give exactly one of paths, remote, unsure or ambiguous");
            }
            try {
                return new SpellingAnswer(spelling, answer(given));
            } catch (InvalidValueException e) {
                throw new MalformedReplyException("Place " + spelling + ": " + e.getMessage());
            }
        }

        private PlaceAnswer answer(@Nullable List<List<StepJson>> given) {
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
