package io.github.akolpako.jobscrawler.application.port.out.evaluation;

import io.github.akolpako.jobscrawler.application.port.in.evaluation.FilterSubmission;
import io.github.akolpako.jobscrawler.application.port.in.place.SpellingAnswer;
import io.github.akolpako.jobscrawler.domain.model.TokenUsage;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/** What the model answered on a filter batch: verdicts and answers on places, or an answer not in their shape. */
public sealed interface FilterReply {

    /** Of every request the call took, failed answers included. */
    TokenUsage usage();

    /** The answer as the model gave it, to hand back in a {@link ModelCorrection}. */
    String answer();

    /** Why the model ended its turn, as the provider gave it; {@code null} when it gave none. */
    @Nullable
    String stopReason();

    /**
     * @param invalid       the verdicts not in the shape asked for; the others stand
     * @param invalidPlaces the answers on places not in the shape asked for; the others stand
     * @param unnamed       how many parts of the answer named nothing they are about; they are dropped
     */
    record Answered(
            List<FilterSubmission> verdicts,
            List<SpellingAnswer> places,
            TokenUsage usage,
            String answer,
            List<InvalidPart> invalid,
            List<InvalidPart> invalidPlaces,
            @Nullable String stopReason,
            int unnamed)
            implements FilterReply {

        public Answered {
            verdicts = List.copyOf(verdicts);
            places = List.copyOf(places);
            Objects.requireNonNull(usage, "usage");
            Objects.requireNonNull(answer, "answer");
            invalid = List.copyOf(invalid);
            invalidPlaces = List.copyOf(invalidPlaces);
            if (unnamed < 0) {
                throw new IllegalArgumentException("negative count of unnamed parts");
            }
        }

        public Answered(List<FilterSubmission> verdicts, List<SpellingAnswer> places, TokenUsage usage, String answer) {
            this(verdicts, places, usage, answer, List.of(), List.of(), null, 0);
        }
    }

    /** @param problem English, what is wrong with the shape of the answer */
    record Malformed(
            String problem,
            TokenUsage usage,
            String answer,
            @Nullable String stopReason) implements FilterReply {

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
