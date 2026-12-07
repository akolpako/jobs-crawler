package io.github.akolpako.jobscrawler.application.port.out.evaluation;

import io.github.akolpako.jobscrawler.application.port.in.evaluation.RatingSubmission;
import io.github.akolpako.jobscrawler.domain.model.TokenUsage;
import java.util.List;
import java.util.Objects;

/** What the model answered on a rating batch: a rating or rejection per vacancy, or an answer not in their shape. */
public sealed interface RatingReply {

    /** Of every request the call took, failed answers included. */
    TokenUsage usage();

    /** The answer as the model gave it, to hand back in a {@link ModelCorrection}. */
    String answer();

    /** @param invalid the ratings not in the shape asked for, one per vacancy; the others stand */
    record Answered(List<RatingSubmission> ratings, TokenUsage usage, String answer, List<InvalidPart> invalid)
            implements RatingReply {

        public Answered {
            ratings = List.copyOf(ratings);
            Objects.requireNonNull(usage, "usage");
            Objects.requireNonNull(answer, "answer");
            invalid = List.copyOf(invalid);
        }

        public Answered(List<RatingSubmission> ratings, TokenUsage usage, String answer) {
            this(ratings, usage, answer, List.of());
        }
    }

    /** @param problem English, what is wrong with the shape of the answer */
    record Malformed(String problem, TokenUsage usage, String answer) implements RatingReply {

        public Malformed {
            Objects.requireNonNull(problem, "problem");
            Objects.requireNonNull(usage, "usage");
            Objects.requireNonNull(answer, "answer");
        }
    }
}
