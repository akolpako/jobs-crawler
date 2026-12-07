package io.github.akolpako.jobscrawler.adapter.in.rest.run;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ApiKeys;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.domain.run.RefusedVacancy;
import io.github.akolpako.jobscrawler.domain.run.RunStage;
import org.jspecify.annotations.Nullable;

/**
 * A vacancy a run of the built-in evaluation gave up on.
 *
 * @param stage  filter or rating
 * @param reason in English, the last refusal of the server or what was wrong with the model's answer
 * @param role the role of the vacancy when the run gave up on it; {@code null} for runs before the server kept it
 * @param company its company then; {@code null} when it names none, or as {@code role}
 */
record RunRefusedBody(
        String vacancyId,
        @KeysOf(RunStage.class) String stage,
        int criteriaVersion,
        String reason,
        @Nullable String role,
        @Nullable String company) {

    static RunRefusedBody from(RefusedVacancy refused) {
        return new RunRefusedBody(
                refused.vacancyId(),
                ApiKeys.of(refused.stage()),
                refused.criteriaVersion(),
                refused.reason(),
                refused.role(),
                refused.company());
    }
}
