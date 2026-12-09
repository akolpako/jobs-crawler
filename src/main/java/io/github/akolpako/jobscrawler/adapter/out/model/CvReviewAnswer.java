package io.github.akolpako.jobscrawler.adapter.out.model;

import io.github.akolpako.jobscrawler.domain.cv.advice.AdvicePriority;
import io.github.akolpako.jobscrawler.domain.cv.advice.CvArea;
import io.github.akolpako.jobscrawler.domain.cv.advice.CvRecommendation;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * The input of the tool {@code submit_cv_review}. Whether the quotes and numbers hold is the use case's to judge; a
 * field missing or a key unknown is a {@link MalformedReplyException}.
 */
record CvReviewAnswer(@Nullable List<RecommendationJson> recommendations) {

    List<CvRecommendation> toDomain() {
        List<RecommendationJson> given = recommendations;
        return given == null
                ? List.of()
                : given.stream().map(RecommendationJson::toDomain).toList();
    }

    record RecommendationJson(
            @Nullable String area,
            @Nullable String priority,
            @Nullable String cvQuote,
            @Nullable String problem,
            @Nullable String suggestion) {

        CvRecommendation toDomain() {
            return new CvRecommendation(
                    ReplyFields.parse(CvArea.class, ReplyFields.required(area, "area")),
                    ReplyFields.parse(AdvicePriority.class, ReplyFields.required(priority, "priority")),
                    ReplyFields.required(cvQuote, "cvQuote"),
                    ReplyFields.required(problem, "problem"),
                    ReplyFields.required(suggestion, "suggestion"));
        }
    }
}
