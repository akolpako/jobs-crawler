package io.github.akolpako.jobscrawler.domain.run;

import java.util.Objects;

/**
 * A vacancy a run of the built-in evaluation gave up on: the model gave no verdict the server took, even after
 * corrections. Runs of the next days pass it over while the criteria stay the same; the agent still gets it.
 *
 * @param stage  {@link RunStage#FILTER} or {@link RunStage#RATING}
 * @param reason English, the last refusal of the server or what was wrong with the answer
 */
public record RefusedVacancy(String vacancyId, RunStage stage, int criteriaVersion, String reason) {

    public RefusedVacancy {
        Objects.requireNonNull(vacancyId, "vacancyId");
        Objects.requireNonNull(stage, "stage");
        Objects.requireNonNull(reason, "reason");
        if (stage != RunStage.FILTER && stage != RunStage.RATING) {
            throw new IllegalArgumentException("A vacancy is refused at the filter or the rating, not at " + stage);
        }
    }
}
