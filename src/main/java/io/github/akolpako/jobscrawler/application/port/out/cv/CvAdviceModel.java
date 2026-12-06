package io.github.akolpako.jobscrawler.application.port.out.cv;

import io.github.akolpako.jobscrawler.application.port.out.model.ProviderException;

/** A model of a provider, called by the server for recommendations on the CV. */
public interface CvAdviceModel {

    /**
     * Asks for the general recommendations on the CV.
     *
     * @throws ProviderException when the provider gave no answer
     */
    CvReviewReply review(CvReviewCall call);

    /**
     * Asks for the words of a vacancy and the recommendations on the CV for it.
     *
     * @throws ProviderException when the provider gave no answer
     */
    CvFitReply fit(CvFitCall call);
}
