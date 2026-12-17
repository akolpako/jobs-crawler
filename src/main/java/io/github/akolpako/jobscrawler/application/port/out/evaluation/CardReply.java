package io.github.akolpako.jobscrawler.application.port.out.evaluation;

import io.github.akolpako.jobscrawler.domain.model.TokenUsage;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/** What the model answered on a list of cards: verdicts, or an answer not in their shape. */
public sealed interface CardReply {

    /** Of every request the call took, failed answers included. */
    TokenUsage usage();

    /** The answer as the model gave it, to hand back in a {@link ModelCorrection}. */
    String answer();

    /** Why the model ended its turn, as the provider gave it; {@code null} when it gave none. */
    @Nullable
    String stopReason();

    /**
     * @param invalid the verdicts not in the shape asked for; the others stand
     * @param unnamed how many verdicts named no vacancy; they are dropped
     */
    record Answered(
            List<CardSubmission> verdicts,
            TokenUsage usage,
            String answer,
            List<InvalidPart> invalid,
            @Nullable String stopReason,
            int unnamed)
            implements CardReply {

        public Answered {
            verdicts = List.copyOf(verdicts);
            Objects.requireNonNull(usage, "usage");
            Objects.requireNonNull(answer, "answer");
            invalid = List.copyOf(invalid);
            if (unnamed < 0) {
                throw new IllegalArgumentException("negative count of unnamed parts");
            }
        }
    }

    /** @param problem English, what is wrong with the shape of the answer */
    record Malformed(
            String problem,
            TokenUsage usage,
            String answer,
            @Nullable String stopReason) implements CardReply {

        public Malformed {
            Objects.requireNonNull(problem, "problem");
            Objects.requireNonNull(usage, "usage");
            Objects.requireNonNull(answer, "answer");
        }
    }
}
