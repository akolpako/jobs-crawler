package io.github.akolpako.jobscrawler.application.cv;

import io.github.akolpako.jobscrawler.application.model.RunMeter;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelCorrection;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelTarget;
import io.github.akolpako.jobscrawler.domain.cv.Cv;
import io.github.akolpako.jobscrawler.domain.cv.advice.AdviceChecks;
import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * One call for recommendations once its model is chosen: the CV as it was when the call started, the model and the
 * meter of its run.
 */
record AdviceCall(String runId, Cv cv, ModelTarget target, MainLanguage language, RunMeter meter) {

    /** How many times an answer goes back to the model for a correction before its faulty items are dropped. */
    static final int MAX_CORRECTIONS = 2;

    AdviceCall {
        Objects.requireNonNull(runId, "runId");
        Objects.requireNonNull(cv, "cv");
        Objects.requireNonNull(target, "target");
        Objects.requireNonNull(language, "language");
        Objects.requireNonNull(meter, "meter");
    }

    /** The answer and what the server refuses in it, for the model to correct. */
    static ModelCorrection correction(String answer, List<AdviceChecks.Problem> problems) {
        return new ModelCorrection(
                answer, problems.stream().map(AdviceChecks.Problem::correction).collect(Collectors.joining("; ")));
    }

    /** Records the items dropped in the errors of the run, and keeps the others in their order. */
    <T> List<T> kept(List<T> items, List<AdviceChecks.Problem> problems) {
        problems.forEach(problem -> meter.change(run -> run.addError(problem.dropped())));
        Set<Integer> dropped =
                problems.stream().map(AdviceChecks.Problem::index).collect(Collectors.toSet());
        return IntStream.range(0, items.size())
                .filter(index -> !dropped.contains(index))
                .mapToObj(items::get)
                .toList();
    }

    /** The answer was not in the shape asked for even after the corrections: the run fails as a fault. */
    void malformed(String problem) {
        meter.change(run -> run.addError("The model gave no answer in the shape asked for: " + problem));
    }
}
