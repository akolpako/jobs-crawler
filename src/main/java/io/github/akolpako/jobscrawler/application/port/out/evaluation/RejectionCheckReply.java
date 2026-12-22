package io.github.akolpako.jobscrawler.application.port.out.evaluation;

import io.github.akolpako.jobscrawler.domain.model.TokenUsage;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/** What the model answered on a check of rejections: an answer per claim, or an answer not in their shape. */
public sealed interface RejectionCheckReply extends ModelReply {

    /** @param invalid the answers on claims not in the shape asked for; the others stand */
    record Answered(
            List<ClaimAnswer> answers,
            TokenUsage usage,
            String answer,
            List<InvalidPart> invalid,
            @Nullable String stopReason)
            implements RejectionCheckReply {

        public Answered {
            answers = List.copyOf(answers);
            Objects.requireNonNull(usage, "usage");
            Objects.requireNonNull(answer, "answer");
            invalid = List.copyOf(invalid);
        }
    }

    /** @param problem English, what is wrong with the shape of the answer */
    record Malformed(
            String problem,
            TokenUsage usage,
            String answer,
            @Nullable String stopReason) implements RejectionCheckReply {

        public Malformed {
            Objects.requireNonNull(problem, "problem");
            Objects.requireNonNull(usage, "usage");
            Objects.requireNonNull(answer, "answer");
        }
    }
}
