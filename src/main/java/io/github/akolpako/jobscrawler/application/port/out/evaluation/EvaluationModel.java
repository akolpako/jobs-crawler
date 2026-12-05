package io.github.akolpako.jobscrawler.application.port.out.evaluation;

import io.github.akolpako.jobscrawler.application.port.out.model.ProviderException;

/** A model of a provider, called by the server's own run of the evaluation, one step at a time. */
public interface EvaluationModel {

    /**
     * Asks for the verdicts on the vacancies of a filter batch and the answers on its places.
     *
     * @throws ProviderException when the provider gave no answer
     */
    FilterReply filter(FilterCall call);
}
