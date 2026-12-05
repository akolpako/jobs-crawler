package io.github.akolpako.jobscrawler.application.evaluation;

import io.github.akolpako.jobscrawler.application.port.in.evaluation.EvaluateUseCase;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.EvaluationActivity;
import io.github.akolpako.jobscrawler.application.port.in.place.CountSpellingsUseCase;
import java.util.Objects;

/** What waits for an evaluation: vacancies to filter or rate, and spellings of places to recognise. */
public record WaitingWork(EvaluateUseCase evaluation, CountSpellingsUseCase spellings) {

    public WaitingWork {
        Objects.requireNonNull(evaluation, "evaluation");
        Objects.requireNonNull(spellings, "spellings");
    }

    boolean none() {
        int vacancies = evaluation.activity().stream()
                .mapToInt(EvaluationActivity::waiting)
                .sum();
        return vacancies == 0 && spellings.waitingForAgent() == 0;
    }
}
