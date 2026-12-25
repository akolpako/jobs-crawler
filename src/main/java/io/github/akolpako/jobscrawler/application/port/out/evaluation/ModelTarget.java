package io.github.akolpako.jobscrawler.application.port.out.evaluation;

import io.github.akolpako.jobscrawler.application.port.out.model.CallCancel;
import io.github.akolpako.jobscrawler.domain.model.Effort;
import io.github.akolpako.jobscrawler.domain.model.ModelRef;
import io.github.akolpako.jobscrawler.domain.model.ProviderAccess;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * Which model a call goes to and what opens its provider.
 *
 * @param effort     {@code null} when the request names none
 * @param forcedToolChoice whether the model can be made to call the tool of its answer; one that thinks before it
 *     answers cannot, and is asked to call it instead
 * @param ratingForcedToolChoice the same for the rating of vacancies, the only call that reads it
 * @param cancel     whether the caller gave the call up, asked while the client waits to send it again
 */
public record ModelTarget(
        ProviderKind provider,
        ProviderAccess access,
        String model,
        @Nullable Effort effort,
        boolean forcedToolChoice,
        boolean ratingForcedToolChoice,
        CallCancel cancel) {

    public ModelTarget {
        Objects.requireNonNull(provider, "provider");
        Objects.requireNonNull(access, "access");
        Objects.requireNonNull(model, "model");
        Objects.requireNonNull(cancel, "cancel");
    }

    /** A model without a level of effort that rates the way it answers every other call. */
    public ModelTarget(
            ProviderKind provider, ProviderAccess access, String model, boolean forcedToolChoice, CallCancel cancel) {
        this(provider, access, model, null, forcedToolChoice, forcedToolChoice, cancel);
    }

    /** A call nobody gives up. */
    public ModelTarget(ProviderKind provider, ProviderAccess access, String model, boolean forcedToolChoice) {
        this(provider, access, model, forcedToolChoice, CallCancel.NEVER);
    }

    /** The model without the access. */
    public ModelRef ref() {
        return new ModelRef(provider, model);
    }

    public ModelTarget withCancel(CallCancel cancel) {
        return new ModelTarget(provider, access, model, effort, forcedToolChoice, ratingForcedToolChoice, cancel);
    }

    /** Whether the model thinks before it rates, though it answers every other call at once. */
    public boolean thinksOnlyToRate() {
        return forcedToolChoice && !ratingForcedToolChoice;
    }
}
