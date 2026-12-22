package io.github.akolpako.jobscrawler.application.port.out.evaluation;

import io.github.akolpako.jobscrawler.domain.model.TokenUsage;
import org.jspecify.annotations.Nullable;

/** What every answer of a model carries, in shape or not. */
public interface ModelReply {

    /** Of every request the call took, failed answers included. */
    TokenUsage usage();

    /** The answer as the model gave it, to hand back in a {@link ModelCorrection}. */
    String answer();

    /** Why the model ended its turn, as the provider gave it; {@code null} when it gave none. */
    @Nullable
    String stopReason();
}
