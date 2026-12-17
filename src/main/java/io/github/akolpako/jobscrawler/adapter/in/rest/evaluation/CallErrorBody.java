package io.github.akolpako.jobscrawler.adapter.in.rest.evaluation;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ApiKeys;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CallError;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CallErrorKind;

/**
 * Why the server did not take a vacancy.
 *
 * @param problem in English, as the model was told it
 */
record CallErrorBody(
        String vacancyId, @KeysOf(CallErrorKind.class) String kind, String problem) {

    static CallErrorBody from(CallError error) {
        return new CallErrorBody(error.vacancyId(), ApiKeys.of(error.kind()), error.problem());
    }
}
