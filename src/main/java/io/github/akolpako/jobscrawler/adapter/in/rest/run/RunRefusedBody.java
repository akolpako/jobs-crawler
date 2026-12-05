package io.github.akolpako.jobscrawler.adapter.in.rest.run;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ApiKeys;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.domain.run.RefusedVacancy;
import io.github.akolpako.jobscrawler.domain.run.RunStage;

/**
 * A vacancy a run of the built-in evaluation gave up on.
 *
 * @param stage  filter or rating
 * @param reason in English, the last refusal of the server or what was wrong with the model's answer
 */
record RunRefusedBody(
        String vacancyId, @KeysOf(RunStage.class) String stage, int criteriaVersion, String reason) {

    static RunRefusedBody from(RefusedVacancy refused) {
        return new RunRefusedBody(
                refused.vacancyId(), ApiKeys.of(refused.stage()), refused.criteriaVersion(), refused.reason());
    }
}
