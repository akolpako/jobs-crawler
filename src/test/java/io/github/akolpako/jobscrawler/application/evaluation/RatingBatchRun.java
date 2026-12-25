package io.github.akolpako.jobscrawler.application.evaluation;

import io.github.akolpako.jobscrawler.adapter.out.model.MeasuredModel;
import io.github.akolpako.jobscrawler.adapter.out.model.MeasuredModel.Exchange;
import io.github.akolpako.jobscrawler.application.evaluation.MeasurementStores.Access;
import io.github.akolpako.jobscrawler.application.evaluation.RatingOutcome.First;
import io.github.akolpako.jobscrawler.application.evaluation.RatingOutcome.Verdict;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CallError;
import io.github.akolpako.jobscrawler.domain.evaluation.FilterResult;
import io.github.akolpako.jobscrawler.domain.evaluation.Rating;
import io.github.akolpako.jobscrawler.domain.evaluation.RuleBreach;
import io.github.akolpako.jobscrawler.domain.evaluation.Score;
import io.github.akolpako.jobscrawler.domain.model.AiTask;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;
import tools.jackson.databind.JsonNode;

/**
 * One batch of made-up vacancies, passed by the filter, through the rating step of the server, without briefs and
 * translations. Only the model is outside.
 */
final class RatingBatchRun {

    private static final int CRITERIA_VERSION = 1;

    private final MeasurementStores stores;
    private final FilterRules rules;
    private final MeasuredModel model;

    RatingBatchRun(FilterRules rules, MeasuredModel model) {
        this.stores = new MeasurementStores(rules);
        this.rules = rules;
        this.model = model;
    }

    /** @param failure why the step ended early; empty when it went through the batch */
    record Result(List<RatingOutcome> outcomes, Optional<String> failure) {}

    Result rate(List<FilterCase> batch, Access access) {
        List<String> ids = batch.stream()
                .map(vacancy -> stores.store(vacancy, fixture -> fixture.passed(CRITERIA_VERSION)))
                .toList();
        Optional<String> failure = stores.run(
                model,
                access,
                AiTask.RATING,
                (meter, steps, target, scope) -> new BuiltInRating(
                                meter,
                                steps,
                                target,
                                scope,
                                new RatingFollowUps(
                                        new BuiltInBriefs(meter, steps, null, false),
                                        new BuiltInTranslations(meter, steps, target, false)))
                        .run());
        List<RatingOutcome> outcomes = new ArrayList<>();
        for (int i = 0; i < batch.size(); i++) {
            outcomes.add(outcome(batch.get(i), stores.vacancy(ids.get(i))));
        }
        return new Result(List.copyOf(outcomes), failure);
    }

    private RatingOutcome outcome(FilterCase vacancy, Vacancy stored) {
        String id = Objects.requireNonNull(stored.id());
        Verdict verdict = switch (stored.status()) {
            case NEW -> Verdict.RATED;
            case FILTERED -> Verdict.REJECTED;
            default -> Verdict.MISSING;
        };
        List<RuleBreach> breaches = verdict == Verdict.REJECTED
                ? stored.evaluation().findFilter().map(FilterResult::rules).orElse(List.of())
                : List.of();
        return new RatingOutcome(
                vacancy,
                rules,
                verdict,
                breaches.stream().map(RuleBreach::criterion).toList(),
                verdict == Verdict.RATED
                        ? stored.evaluation()
                                .findRating()
                                .map(RatingBatchRun::words)
                                .orElse("")
                        : words(breaches),
                first(id),
                corrections(id),
                problems(id));
    }

    private static String words(Rating rating) {
        Score score = rating.score();
        return rating.group() + (score == null ? "" : " " + score.value());
    }

    private static String words(List<RuleBreach> breaches) {
        return breaches.stream()
                .map(breach -> breach.criterion() + " \"" + breach.quote() + "\"")
                .collect(Collectors.joining(", "));
    }

    private int corrections(String id) {
        long asked = stores.calls().stream()
                .filter(call -> call.outcome().asked().contains(id))
                .count();
        return (int) Math.max(0, asked - 1);
    }

    private List<String> problems(String id) {
        return stores.calls().stream()
                .flatMap(call -> call.outcome().errors().stream())
                .filter(error -> id.equals(error.vacancyId()))
                .map(CallError::problem)
                .toList();
    }

    private First first(String id) {
        return model.exchanges().stream()
                .filter(exchange -> exchange.tool().equals("submit_rating"))
                .findFirst()
                .map(Exchange::input)
                .flatMap(input -> input.path("ratings")
                        .valueStream()
                        .filter(rating -> rating.path("vacancyId").asString("").equals(id))
                        .findFirst())
                .map(RatingBatchRun::said)
                .orElse(First.NONE);
    }

    private static First said(JsonNode rating) {
        JsonNode reject = rating.path("reject");
        boolean told = !reject.path("criterion").asString("").isBlank()
                && !reject.path("quote").asString("").isBlank();
        return switch (rating.path("verdict").asString("")) {
            case "rate" -> First.RATE;
            case "reject" -> told ? First.REJECT : First.BARE_REJECT;
            default -> First.NONE;
        };
    }
}
