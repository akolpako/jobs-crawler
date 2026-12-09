package io.github.akolpako.jobscrawler.adapter.out.mongo;

import io.github.akolpako.jobscrawler.domain.cv.advice.AdviceAuthor;
import io.github.akolpako.jobscrawler.domain.cv.advice.AdvicePriority;
import io.github.akolpako.jobscrawler.domain.cv.advice.CvFitAdvice;
import io.github.akolpako.jobscrawler.domain.cv.advice.FitKeyword;
import io.github.akolpako.jobscrawler.domain.cv.advice.FitKind;
import io.github.akolpako.jobscrawler.domain.cv.advice.FitRecommendation;
import io.github.akolpako.jobscrawler.domain.cv.advice.KeywordImportance;
import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * The recommendations on the CV for one vacancy, under the vacancy's id. Neither export carries them: they quote the
 * CV.
 *
 * @param runId absent when the agent wrote them
 */
@Document(CvFitDocument.COLLECTION)
public record CvFitDocument(
        @Id String id,
        String cvId,
        Instant at,
        String by,
        String model,
        String language,
        @Nullable String runId,
        List<KeywordDocument> keywords,
        List<RecommendationDocument> recommendations,
        @Version @Nullable Long version) {

    public static final String COLLECTION = "cv_fits";

    public static CvFitDocument from(CvFitAdvice advice) {
        return new CvFitDocument(
                advice.vacancyId(),
                advice.cvId(),
                advice.at(),
                Keys.of(advice.by()),
                advice.model(),
                advice.language().key(),
                advice.runId(),
                advice.keywords().stream().map(KeywordDocument::from).toList(),
                advice.recommendations().stream()
                        .map(RecommendationDocument::from)
                        .toList(),
                advice.version());
    }

    public CvFitAdvice toDomain() {
        return new CvFitAdvice(
                id,
                cvId,
                at,
                Keys.parse(AdviceAuthor.class, by),
                model,
                MainLanguage.of(language),
                runId,
                keywords.stream().map(KeywordDocument::toDomain).toList(),
                recommendations.stream().map(RecommendationDocument::toDomain).toList(),
                version);
    }

    record KeywordDocument(String term, List<String> alsoAs, String importance, String vacancyQuote) {

        static KeywordDocument from(FitKeyword keyword) {
            return new KeywordDocument(
                    keyword.term(), keyword.alsoAs(), Keys.of(keyword.importance()), keyword.vacancyQuote());
        }

        FitKeyword toDomain() {
            return new FitKeyword(term, alsoAs, Keys.parse(KeywordImportance.class, importance), vacancyQuote);
        }
    }

    record RecommendationDocument(
            String kind, String priority, String vacancyQuote, String cvQuote, String suggestion) {

        static RecommendationDocument from(FitRecommendation recommendation) {
            return new RecommendationDocument(
                    Keys.of(recommendation.kind()),
                    Keys.of(recommendation.priority()),
                    recommendation.vacancyQuote(),
                    recommendation.cvQuote(),
                    recommendation.suggestion());
        }

        FitRecommendation toDomain() {
            return new FitRecommendation(
                    Keys.parse(FitKind.class, kind),
                    Keys.parse(AdvicePriority.class, priority),
                    vacancyQuote,
                    cvQuote,
                    suggestion);
        }
    }
}
