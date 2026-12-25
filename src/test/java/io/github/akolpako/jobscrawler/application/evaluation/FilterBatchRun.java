package io.github.akolpako.jobscrawler.application.evaluation;

import io.github.akolpako.jobscrawler.adapter.out.model.MeasuredModel;
import io.github.akolpako.jobscrawler.adapter.out.model.MeasuredModel.Exchange;
import io.github.akolpako.jobscrawler.application.evaluation.FilterOutcome.Breach;
import io.github.akolpako.jobscrawler.application.evaluation.FilterOutcome.Check;
import io.github.akolpako.jobscrawler.application.evaluation.FilterOutcome.Verdict;
import io.github.akolpako.jobscrawler.application.evaluation.MeasurementStores.Access;
import io.github.akolpako.jobscrawler.domain.evaluation.FilterResult;
import io.github.akolpako.jobscrawler.domain.evaluation.RuleBreach;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyFixture;
import io.github.akolpako.jobscrawler.domain.model.AiTask;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * One batch of made-up vacancies through the built-in filter of the server, on stores of its own in memory. Only the
 * model is outside.
 */
final class FilterBatchRun {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final MeasurementStores stores;
    private final FilterRules rules;
    private final MeasuredModel model;

    FilterBatchRun(FilterRules rules, MeasuredModel model) {
        this.stores = new MeasurementStores(rules);
        this.rules = rules;
        this.model = model;
    }

    /** @param failure why the filter ended early; empty when it went through the batch */
    record Result(List<FilterOutcome> outcomes, Optional<String> failure) {}

    Result filter(List<FilterCase> batch, Access access) {
        List<String> ids = batch.stream()
                .map(vacancy -> stores.store(vacancy, VacancyFixture::fetched))
                .toList();
        Optional<String> failure = stores.run(
                model,
                access,
                AiTask.HARD_RULES,
                (meter, steps, target, scope) -> new BuiltInFilter(meter, steps, target, target, scope).run());
        List<FilterOutcome> outcomes = new ArrayList<>();
        for (int i = 0; i < batch.size(); i++) {
            outcomes.add(outcome(batch.get(i), stores.vacancy(ids.get(i))));
        }
        return new Result(List.copyOf(outcomes), failure);
    }

    private FilterOutcome outcome(FilterCase vacancy, Vacancy stored) {
        Verdict verdict = switch (stored.status()) {
            case PASSED -> Verdict.PASSED;
            case FILTERED -> Verdict.REJECTED;
            default -> Verdict.MISSING;
        };
        String id = Objects.requireNonNull(stored.id());
        Optional<FilterResult> filter = stored.evaluation().findFilter();
        List<Check> checks = model.exchanges().stream()
                .filter(exchange -> exchange.tool().equals("submit_filter_check"))
                .flatMap(exchange -> checksOf(exchange, id).stream())
                .toList();
        return new FilterOutcome(
                vacancy,
                rules,
                verdict,
                claimed(id),
                breaches(filter.map(FilterResult::rules).orElse(List.of())),
                breaches(filter.map(FilterResult::unconfirmed).orElse(List.of())),
                checks);
    }

    private static List<Breach> breaches(List<RuleBreach> rules) {
        return rules.stream()
                .map(breach -> new Breach(
                        breach.criterion(),
                        Objects.requireNonNullElse(breach.quote(), ""),
                        Objects.requireNonNullElse(breach.found(), "")))
                .toList();
    }

    /** What the filter itself rejected the vacancy by; the last answer that judges it counts, as a correction does. */
    private List<Breach> claimed(String vacancyId) {
        return model.exchanges().stream()
                .filter(exchange -> exchange.tool().equals("submit_filter"))
                .map(Exchange::input)
                .filter(Objects::nonNull)
                .flatMap(input -> input.path("verdicts").valueStream())
                .filter(verdict -> verdict.path("vacancyId").asString("").equals(vacancyId))
                .reduce((_, later) -> later)
                .filter(verdict -> verdict.path("verdict").asString("").equals("reject"))
                .map(verdict -> verdict.path("rules")
                        .valueStream()
                        .map(rule -> new Breach(
                                rule.path("criterion").asString(""),
                                rule.path("quote").asString(""),
                                rule.path("found").asString("")))
                        .toList())
                .orElse(List.of());
    }

    /** The answers on the claims about one vacancy; the message of the request says which claim is about which. */
    private static List<Check> checksOf(Exchange exchange, String vacancyId) {
        JsonNode input = exchange.input();
        if (input == null) {
            return List.of();
        }
        List<Check> checks = new ArrayList<>();
        JsonNode claims =
                JSON.readTree(exchange.message().substring(exchange.message().indexOf('{')));
        for (JsonNode claim : claims.path("claims")) {
            for (JsonNode answer : input.path("claims")) {
                if (claim.path("vacancyId").asString("").equals(vacancyId)
                        && answer.path("claim")
                                .asString("")
                                .equals(claim.path("claim").asString(""))) {
                    checks.add(new Check(
                            claim.path("rule").path("label").asString(""),
                            claim.path("quote").asString(""),
                            answer.path("states").asString(""),
                            answer.path("failCase").asString(""),
                            answer.path("breaks").asString("")));
                }
            }
        }
        return checks;
    }
}
