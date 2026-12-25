package io.github.akolpako.jobscrawler.application.port.out.evaluation;

import io.github.akolpako.jobscrawler.application.port.out.model.CallCancel;
import io.github.akolpako.jobscrawler.domain.model.ApiKey;
import io.github.akolpako.jobscrawler.domain.model.ModelRef;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import java.util.Objects;

/**
 * Which model a call goes to and with which key.
 *
 * @param forcedToolChoice whether the model can be made to call the tool of its answer; one that thinks before it
 *     answers cannot, and is asked to call it instead
 * @param ratingForcedToolChoice the same for the rating of vacancies, the only call that reads it
 * @param cancel     whether the caller gave the call up, asked while the client waits to send it again
 */
public record ModelTarget(
        ProviderKind provider,
        ApiKey key,
        String model,
        boolean forcedToolChoice,
        boolean ratingForcedToolChoice,
        CallCancel cancel) {

    public ModelTarget {
        Objects.requireNonNull(provider, "provider");
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(model, "model");
        Objects.requireNonNull(cancel, "cancel");
    }

    /** A model that rates the way it answers every other call. */
    public ModelTarget(ProviderKind provider, ApiKey key, String model, boolean forcedToolChoice, CallCancel cancel) {
        this(provider, key, model, forcedToolChoice, forcedToolChoice, cancel);
    }

    /** A call nobody gives up. */
    public ModelTarget(ProviderKind provider, ApiKey key, String model, boolean forcedToolChoice) {
        this(provider, key, model, forcedToolChoice, CallCancel.NEVER);
    }

    /** The model without the key. */
    public ModelRef ref() {
        return new ModelRef(provider, model);
    }

    public ModelTarget withCancel(CallCancel cancel) {
        return new ModelTarget(provider, key, model, forcedToolChoice, ratingForcedToolChoice, cancel);
    }

    /** Whether the model thinks before it rates, though it answers every other call at once. */
    public boolean thinksOnlyToRate() {
        return forcedToolChoice && !ratingForcedToolChoice;
    }
}
