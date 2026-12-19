package io.github.akolpako.jobscrawler.application.port.out.evaluation;

import io.github.akolpako.jobscrawler.application.port.in.evaluation.RatingSubmission;
import io.github.akolpako.jobscrawler.domain.model.TokenUsage;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/** What the model answered on a rating batch: a rating or rejection per vacancy, or an answer not in their shape. */
public sealed interface RatingReply {

    /** Of every request the call took, failed answers included. */
    TokenUsage usage();

    /** The answer as the model gave it, to hand back in a {@link ModelCorrection}. */
    String answer();

    /** Why the model ended its turn, as the provider gave it; {@code null} when it gave none. */
    @Nullable
    String stopReason();

    /**
     * @param invalid  the ratings not in the shape asked for; the others stand
     * @param unquoted the ratings {@code invalid} names only because a minus has neither a quote nor an empty one; they
     *                 may be stored as they are when the model gives no better ones
     * @param unnamed  how many parts of the answer named nothing they are about; they are dropped
     */
    record Answered(
            List<RatingSubmission> ratings,
            TokenUsage usage,
            String answer,
            List<InvalidPart> invalid,
            List<RatingSubmission> unquoted,
            @Nullable String stopReason,
            int unnamed)
            implements RatingReply {

        public Answered {
            ratings = List.copyOf(ratings);
            Objects.requireNonNull(usage, "usage");
            Objects.requireNonNull(answer, "answer");
            invalid = List.copyOf(invalid);
            unquoted = List.copyOf(unquoted);
            if (unnamed < 0) {
                throw new IllegalArgumentException("negative count of unnamed parts");
            }
        }

        public Answered(List<RatingSubmission> ratings, TokenUsage usage, String answer, List<InvalidPart> invalid) {
            this(ratings, usage, answer, invalid, List.of(), null, 0);
        }

        public Answered(List<RatingSubmission> ratings, TokenUsage usage, String answer) {
            this(ratings, usage, answer, List.of());
        }
    }

    /** @param problem English, what is wrong with the shape of the answer */
    record Malformed(
            String problem,
            TokenUsage usage,
            String answer,
            @Nullable String stopReason) implements RatingReply {

        public Malformed {
            Objects.requireNonNull(problem, "problem");
            Objects.requireNonNull(usage, "usage");
            Objects.requireNonNull(answer, "answer");
        }

        public Malformed(String problem, TokenUsage usage, String answer) {
            this(problem, usage, answer, null);
        }
    }
}
