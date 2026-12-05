package io.github.akolpako.jobscrawler.application.port.out.evaluation;

import io.github.akolpako.jobscrawler.application.port.in.evaluation.FilterSubmission;
import io.github.akolpako.jobscrawler.application.port.in.place.SpellingAnswer;
import io.github.akolpako.jobscrawler.domain.model.TokenUsage;
import java.util.List;
import java.util.Objects;

/** What the model answered on a filter batch: verdicts and answers on places, or an answer not in their shape. */
public sealed interface FilterReply {

    /** Of every request the call took, failed answers included. */
    TokenUsage usage();

    /** The answer as the model gave it, to hand back in a {@link ModelCorrection}. */
    String answer();

    record Answered(List<FilterSubmission> verdicts, List<SpellingAnswer> places, TokenUsage usage, String answer)
            implements FilterReply {

        public Answered {
            verdicts = List.copyOf(verdicts);
            places = List.copyOf(places);
            Objects.requireNonNull(usage, "usage");
            Objects.requireNonNull(answer, "answer");
        }
    }

    /** @param problem English, what is wrong with the shape of the answer */
    record Malformed(String problem, TokenUsage usage, String answer) implements FilterReply {

        public Malformed {
            Objects.requireNonNull(problem, "problem");
            Objects.requireNonNull(usage, "usage");
            Objects.requireNonNull(answer, "answer");
        }
    }
}
