package io.github.akolpako.jobscrawler.application.evaluation.calls;

import io.github.akolpako.jobscrawler.application.port.in.evaluation.EvaluationStage;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.Retries;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CallCause;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CallError;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CallErrorKind;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CallOutcome;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelCall;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.RecordedCall;
import java.math.BigDecimal;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * The calls that asked again, summed by stage and reason. A correction is made for what the server did not take of the
 * call before it on the same batch, a check of its rejections in between passed over; where the journal lacks that call,
 * the correction has no reason and is not counted.
 */
final class RetryTally {

    private RetryTally() {}

    static List<Retries> of(List<RecordedCall> recorded) {
        Map<Attempt, ModelCall> calls = new HashMap<>();
        recorded.stream()
                .map(RecordedCall::call)
                .forEach(call -> calls.put(new Attempt(call.batchId(), call.stage(), call.attempt()), call));
        Map<Group, Retries> sums = new LinkedHashMap<>();
        recorded.stream()
                .map(RecordedCall::call)
                .forEach(call -> reasons(call, calls)
                        .forEach(reason ->
                                sums.merge(new Group(call.stage(), reason), one(call, reason), RetryTally::sum)));
        return sums.values().stream()
                .sorted(Comparator.comparing(Retries::stage).thenComparing(Retries::reason))
                .toList();
    }

    private static Set<CallErrorKind> reasons(ModelCall call, Map<Attempt, ModelCall> calls) {
        return switch (call.cause()) {
            case FIRST -> Set.of();
            case RED_FLAG -> Set.of(CallErrorKind.RED_FLAG);
            case CORRECTION -> {
                ModelCall before = before(call, calls);
                while (before != null && before.cause() == CallCause.REJECTION_CHECK) {
                    before = before(before, calls);
                }
                yield before == null ? Set.of() : refused(before.outcome());
            }
            case REJECTION_CHECK -> {
                ModelCall before = before(call, calls);
                yield before == null || before.cause() != CallCause.REJECTION_CHECK
                        ? Set.of()
                        : refused(before.outcome());
            }
        };
    }

    private static @Nullable ModelCall before(ModelCall call, Map<Attempt, ModelCall> calls) {
        return calls.get(new Attempt(call.batchId(), call.stage(), call.attempt() - 1));
    }

    private static Set<CallErrorKind> refused(CallOutcome outcome) {
        Set<CallErrorKind> reasons = EnumSet.noneOf(CallErrorKind.class);
        outcome.errors().stream().map(CallError::kind).forEach(reasons::add);
        if (!outcome.missing().isEmpty()) {
            reasons.add(CallErrorKind.MISSING);
        }
        if (!outcome.foreign().isEmpty()) {
            reasons.add(CallErrorKind.FOREIGN);
        }
        if (!outcome.places().wrong().isEmpty()) {
            reasons.add(CallErrorKind.PLACES);
        }
        return reasons;
    }

    private static Retries one(ModelCall call, CallErrorKind reason) {
        return new Retries(call.stage(), reason, 1, call.usage(), call.costUsd());
    }

    private static Retries sum(Retries sum, Retries next) {
        return new Retries(
                sum.stage(),
                sum.reason(),
                sum.calls() + next.calls(),
                sum.tokens().plus(next.tokens()),
                sum(sum.costUsd(), next.costUsd()));
    }

    private static @Nullable BigDecimal sum(@Nullable BigDecimal sum, @Nullable BigDecimal next) {
        if (sum == null) {
            return next;
        }
        return next == null ? sum : sum.add(next);
    }

    private record Attempt(String batchId, EvaluationStage stage, int number) {}

    private record Group(EvaluationStage stage, CallErrorKind reason) {}
}
