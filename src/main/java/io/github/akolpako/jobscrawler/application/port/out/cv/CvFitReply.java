package io.github.akolpako.jobscrawler.application.port.out.cv;

import io.github.akolpako.jobscrawler.domain.cv.advice.FitKeyword;
import io.github.akolpako.jobscrawler.domain.cv.advice.FitRecommendation;
import io.github.akolpako.jobscrawler.domain.model.TokenUsage;
import java.util.List;
import java.util.Objects;

/** What the model answered for a vacancy, or an answer not in its shape. */
public sealed interface CvFitReply {

    /** Of every request the call took, failed answers included. */
    TokenUsage usage();

    /** The answer as the model gave it, to hand back for a correction. */
    String answer();

    record Answered(List<FitKeyword> keywords, List<FitRecommendation> recommendations, TokenUsage usage, String answer)
            implements CvFitReply {

        public Answered {
            keywords = List.copyOf(keywords);
            recommendations = List.copyOf(recommendations);
            Objects.requireNonNull(usage, "usage");
            Objects.requireNonNull(answer, "answer");
        }
    }

    /** @param problem English, what is wrong with the shape of the answer */
    record Malformed(String problem, TokenUsage usage, String answer) implements CvFitReply {

        public Malformed {
            Objects.requireNonNull(problem, "problem");
            Objects.requireNonNull(usage, "usage");
            Objects.requireNonNull(answer, "answer");
        }
    }
}
