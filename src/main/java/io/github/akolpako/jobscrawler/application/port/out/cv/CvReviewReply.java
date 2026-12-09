package io.github.akolpako.jobscrawler.application.port.out.cv;

import io.github.akolpako.jobscrawler.domain.cv.advice.CvRecommendation;
import io.github.akolpako.jobscrawler.domain.model.TokenUsage;
import java.util.List;
import java.util.Objects;

/** What the model answered for the general recommendations, or an answer not in their shape. */
public sealed interface CvReviewReply {

    /** Of every request the call took, failed answers included. */
    TokenUsage usage();

    /** The answer as the model gave it, to hand back for a correction. */
    String answer();

    record Answered(List<CvRecommendation> recommendations, TokenUsage usage, String answer) implements CvReviewReply {

        public Answered {
            recommendations = List.copyOf(recommendations);
            Objects.requireNonNull(usage, "usage");
            Objects.requireNonNull(answer, "answer");
        }
    }

    /** @param problem English, what is wrong with the shape of the answer */
    record Malformed(String problem, TokenUsage usage, String answer) implements CvReviewReply {

        public Malformed {
            Objects.requireNonNull(problem, "problem");
            Objects.requireNonNull(usage, "usage");
            Objects.requireNonNull(answer, "answer");
        }
    }
}
