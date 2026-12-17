package io.github.akolpako.jobscrawler.adapter.in.rest.evaluation;

import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelCorrection;
import org.jspecify.annotations.Nullable;

/**
 * What the server asked the model to fix.
 *
 * @param problem in English
 * @param only    what alone was to be answered again; {@code null} when the whole answer was
 */
record CallCorrectionBody(String problem, @Nullable String only) {

    static CallCorrectionBody from(ModelCorrection correction) {
        return new CallCorrectionBody(correction.problem(), correction.only());
    }
}
