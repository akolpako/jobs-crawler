package io.github.akolpako.jobscrawler.application.fake;

import io.github.akolpako.jobscrawler.application.port.in.evaluation.FilterSubmission;
import io.github.akolpako.jobscrawler.application.port.in.place.SpellingAnswer;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.EvaluationModel;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.FilterCall;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.FilterReply;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderException;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderFailure;
import io.github.akolpako.jobscrawler.domain.evaluation.FilterResult.Verdict;
import io.github.akolpako.jobscrawler.domain.evaluation.FilterVerdict;
import io.github.akolpako.jobscrawler.domain.evaluation.RuleBreach;
import io.github.akolpako.jobscrawler.domain.model.TokenUsage;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;

/**
 * A model that answers each call by the next step of its script, and once the script is used up by
 * {@link #passingAll}; it records every call it got. Every answer uses {@link #USAGE}.
 */
public final class FakeEvaluationModel implements EvaluationModel {

    /** What each call uses. */
    public static final TokenUsage USAGE = new TokenUsage(1_000, 200, 0, 0, 0);

    private final Deque<Function<FilterCall, FilterReply>> script = new ArrayDeque<>();
    private final List<FilterCall> calls = new ArrayList<>();
    private Function<FilterCall, FilterReply> otherwise = FakeEvaluationModel::passingAll;

    /** Answers the next call so. */
    public FakeEvaluationModel then(Function<FilterCall, FilterReply> reply) {
        script.add(reply);
        return this;
    }

    /** Fails the next call as the provider would. */
    public FakeEvaluationModel thenFails(ProviderFailure failure) {
        return then(call -> {
            throw new ProviderException(failure, "Anthropic answered with " + failure);
        });
    }

    /** Answers every call after the script so. */
    public FakeEvaluationModel always(Function<FilterCall, FilterReply> reply) {
        this.otherwise = reply;
        return this;
    }

    public List<FilterCall> calls() {
        return List.copyOf(calls);
    }

    /** The ids of the vacancies of each call, in the order of the calls. */
    public List<List<String>> batches() {
        return calls.stream()
                .map(call -> call.batch().vacancies().stream().map(Vacancy::id).toList())
                .toList();
    }

    @Override
    public FilterReply filter(FilterCall call) {
        calls.add(call);
        Function<FilterCall, FilterReply> next = script.poll();
        return (next == null ? otherwise : next).apply(call);
    }

    /** Every vacancy of the batch passes; places are left unanswered. */
    public static FilterReply passingAll(FilterCall call) {
        return answered(
                call.batch().vacancies().stream().map(FakeEvaluationModel::pass).toList(), List.of());
    }

    public static FilterReply answered(List<FilterSubmission> verdicts, List<SpellingAnswer> places) {
        return new FilterReply.Answered(verdicts, places, USAGE, "answer " + verdicts.size());
    }

    public static FilterReply malformed(String problem) {
        return new FilterReply.Malformed(problem, USAGE, "a text without the tool call");
    }

    public static FilterSubmission pass(Vacancy vacancy) {
        return new FilterSubmission(
                idOf(vacancy), vacancy.role(), new FilterVerdict(Verdict.PASS, List.of(), List.of()));
    }

    /** A rejection on the hard rule {@code rule} quoting the whole text of the vacancy. */
    public static FilterSubmission reject(Vacancy vacancy, String rule) {
        return new FilterSubmission(
                idOf(vacancy),
                vacancy.role(),
                new FilterVerdict(
                        Verdict.REJECT,
                        List.of(new RuleBreach(rule, Objects.requireNonNullElse(vacancy.text(), vacancy.role()))),
                        List.of()));
    }

    /** A verdict under the vacancy's id with another role, which the server refuses. */
    public static FilterSubmission wrongRole(Vacancy vacancy) {
        return new FilterSubmission(
                idOf(vacancy), "Not " + vacancy.role(), new FilterVerdict(Verdict.PASS, List.of(), List.of()));
    }

    private static String idOf(Vacancy vacancy) {
        return Objects.requireNonNull(vacancy.id(), "stored vacancy has no id");
    }
}
