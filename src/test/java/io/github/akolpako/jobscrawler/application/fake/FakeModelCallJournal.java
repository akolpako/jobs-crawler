package io.github.akolpako.jobscrawler.application.fake;

import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelCall;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelCallJournal;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelCorrection;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.RecordedCall;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/** Keeps every model call recorded. */
public final class FakeModelCallJournal implements ModelCallJournal {

    private static final Duration ANSWER_KEPT = Duration.ofDays(30);

    private final List<ModelCall> calls = new ArrayList<>();

    @Override
    public void record(ModelCall call) {
        calls.add(call);
    }

    @Override
    public List<RecordedCall> findByRun(String runId) {
        return IntStream.range(0, calls.size())
                .filter(index -> calls.get(index).runId().equals(runId))
                .mapToObj(this::recorded)
                .sorted(Comparator.comparing(recorded -> recorded.call().at()))
                .toList();
    }

    @Override
    public Optional<String> findAnswer(String runId, String callId, Instant at) {
        return IntStream.range(0, calls.size())
                .filter(index -> id(index).equals(callId))
                .mapToObj(calls::get)
                .filter(call ->
                        call.runId().equals(runId) && at.isBefore(call.at().plus(ANSWER_KEPT)))
                .flatMap(call -> Stream.ofNullable(call.answer()))
                .findFirst();
    }

    /** The calls recorded so far, in order. */
    public List<ModelCall> calls() {
        return List.copyOf(calls);
    }

    private static String id(int index) {
        return "call-" + (index + 1);
    }

    private RecordedCall recorded(int index) {
        ModelCall call = calls.get(index);
        ModelCorrection correction = call.correction();
        ModelCall stored = new ModelCall(
                call.runId(),
                call.stage(),
                call.batchId(),
                call.attempt(),
                call.cause(),
                call.at(),
                call.duration(),
                call.provider(),
                call.model(),
                call.effort(),
                call.usage(),
                call.costUsd(),
                call.stopReason(),
                call.failure(),
                call.outcome(),
                correction == null ? null : new ModelCorrection("", correction.problem(), correction.only()),
                null);
        return new RecordedCall(
                id(index), stored, call.answer() == null ? null : call.at().plus(ANSWER_KEPT));
    }
}
