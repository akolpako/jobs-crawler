package io.github.akolpako.jobscrawler.adapter.out.model;

import io.github.akolpako.jobscrawler.domain.cv.advice.AdvicePriority;
import io.github.akolpako.jobscrawler.domain.cv.advice.FitKeyword;
import io.github.akolpako.jobscrawler.domain.cv.advice.FitKind;
import io.github.akolpako.jobscrawler.domain.cv.advice.FitRecommendation;
import io.github.akolpako.jobscrawler.domain.cv.advice.KeywordImportance;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * The input of the tool {@code submit_cv_fit}. Whether the quotes and numbers hold is the use case's to judge; a
 * field missing or a key unknown is a {@link MalformedReplyException}.
 */
record CvFitAnswer(
        @Nullable List<KeywordJson> keywords, @Nullable List<RecommendationJson> recommendations) {

    List<FitKeyword> keywordsOf() {
        List<KeywordJson> given = keywords;
        return given == null
                ? List.of()
                : given.stream().map(KeywordJson::toDomain).toList();
    }

    List<FitRecommendation> recommendationsOf() {
        List<RecommendationJson> given = recommendations;
        return given == null
                ? List.of()
                : given.stream().map(RecommendationJson::toDomain).toList();
    }

    record KeywordJson(
            @Nullable String term,
            @Nullable List<String> alsoAs,
            @Nullable String importance,
            @Nullable String vacancyQuote) {

        FitKeyword toDomain() {
            List<String> spellings = alsoAs;
            return new FitKeyword(
                    ReplyFields.required(term, "term"),
                    spellings == null ? List.of() : spellings,
                    ReplyFields.parse(KeywordImportance.class, ReplyFields.required(importance, "importance")),
                    ReplyFields.required(vacancyQuote, "vacancyQuote"));
        }
    }

    record RecommendationJson(
            @Nullable String kind,
            @Nullable String priority,
            @Nullable String vacancyQuote,
            @Nullable String cvQuote,
            @Nullable String suggestion) {

        FitRecommendation toDomain() {
            return new FitRecommendation(
                    ReplyFields.parse(FitKind.class, ReplyFields.required(kind, "kind")),
                    ReplyFields.parse(AdvicePriority.class, ReplyFields.required(priority, "priority")),
                    ReplyFields.required(vacancyQuote, "vacancyQuote"),
                    ReplyFields.required(cvQuote, "cvQuote"),
                    ReplyFields.required(suggestion, "suggestion"));
        }
    }
}
