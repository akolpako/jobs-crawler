package io.github.akolpako.jobscrawler.application.port.out.evaluation;

import io.github.akolpako.jobscrawler.application.port.out.model.ProviderException;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;

/** A model of a provider, called by the server's own run of the evaluation, one step at a time. */
public interface EvaluationModel {

    /**
     * Asks for the verdicts on the vacancies of a filter batch and the answers on its places.
     *
     * @throws ProviderException when the provider gave no answer
     */
    FilterReply filter(FilterCall call);

    /**
     * Asks whether the vacancies a filter answer rejects break the rules it names.
     *
     * @throws ProviderException when the provider gave no answer
     */
    RejectionCheckReply checkRejections(RejectionCheckCall call);

    /**
     * Asks for the verdicts on cards of vacancies whose text is not downloaded: whether the card itself shows a hard
     * rule failing, hints at one, or neither.
     *
     * @throws ProviderException when the provider gave no answer
     */
    CardReply screenCards(CardCall call);

    /**
     * Asks for the ratings of the vacancies of a rating batch, without a web search.
     *
     * @throws ProviderException when the provider gave no answer
     */
    RatingReply rate(RatingCall call);

    /**
     * Asks for the short brief of a company; the model searches the web for it.
     *
     * @throws ProviderException when the provider gave no answer
     */
    BriefReply brief(BriefCall call);

    /**
     * Asks for the translation of the text of a rated vacancy into the main language.
     *
     * @throws ProviderException when the provider gave no answer
     */
    TranslationReply translate(TranslationCall call);

    /** Whether the provider searches the web for its models; without it no brief is written. */
    boolean searchesWeb(ProviderKind provider);
}
