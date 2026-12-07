package io.github.akolpako.jobscrawler.application.evaluation;

import io.github.akolpako.jobscrawler.application.port.in.evaluation.EvaluateUseCase;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.EvaluationActivity;
import io.github.akolpako.jobscrawler.application.port.in.place.CountSpellingsUseCase;
import java.util.List;
import java.util.Objects;

/** What waits for an evaluation: vacancies to filter or rate, and spellings of places to recognise. */
public record WaitingWork(EvaluateUseCase evaluation, CountSpellingsUseCase spellings) {

    public WaitingWork {
        Objects.requireNonNull(evaluation, "evaluation");
        Objects.requireNonNull(spellings, "spellings");
    }

    boolean none() {
        return none(evaluation.activity());
    }

    /** {@link #none()} by the activity read already. */
    boolean none(List<EvaluationActivity> activity) {
        int vacancies = activity.stream().mapToInt(EvaluationActivity::waiting).sum();
        return vacancies == 0 && spellings.waitingForAgent() == 0;
    }
}
