package io.github.akolpako.jobscrawler.adapter.out.model;

import io.github.akolpako.jobscrawler.application.port.out.model.ProviderException;
import io.github.akolpako.jobscrawler.domain.model.ApiKey;
import io.github.akolpako.jobscrawler.domain.model.OfferedModel;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import java.util.List;

/**
 * One provider at the level of messages: what to send in, what came back. It retries what the provider asks to retry
 * and turns every other failure into a {@link ProviderException}; the caller decides whether a run goes on. A new
 * provider is a new subpackage with such a client and its test extending {@code ProviderClientContract}.
 */
public interface ProviderClient {

    ProviderKind provider();

    ProviderCapabilities capabilities();

    /**
     * Every model the provider offers the key, retired ones left out, through all pages of its list.
     *
     * @throws ProviderException when the provider refuses the key or cannot be reached
     */
    List<OfferedModel> models(ApiKey key);

    /**
     * The list of {@link #models} for a caller who waits for it: without a retry and given up after a short time.
     *
     * @throws ProviderException as {@link #models} does
     */
    List<OfferedModel> modelsQuickly(ApiKey key);

    /**
     * Sends one request and follows it until the model ends its turn: a paused turn is sent back as it is, an answer
     * cut by the limit of tokens is asked once more with twice the limit, and a model that was asked, not made, to
     * call the tool of the answer and did not is asked once to call it.
     *
     * @return the last answer, with the usage of every call it took
     * @throws ProviderException when the provider gave no answer
     */
    ProviderReply send(ApiKey key, ProviderRequest request);
}
