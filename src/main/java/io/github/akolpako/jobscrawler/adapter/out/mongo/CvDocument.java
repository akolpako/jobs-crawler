package io.github.akolpako.jobscrawler.adapter.out.mongo;

import io.github.akolpako.jobscrawler.domain.cv.Cv;
import io.github.akolpako.jobscrawler.domain.cv.CvExtract;
import io.github.akolpako.jobscrawler.domain.cv.CvFont;
import io.github.akolpako.jobscrawler.domain.cv.CvFormat;
import io.github.akolpako.jobscrawler.domain.cv.advice.AdviceAuthor;
import io.github.akolpako.jobscrawler.domain.cv.advice.AdvicePriority;
import io.github.akolpako.jobscrawler.domain.cv.advice.CvArea;
import io.github.akolpako.jobscrawler.domain.cv.advice.CvRecommendation;
import io.github.akolpako.jobscrawler.domain.cv.advice.CvReview;
import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * The one CV of the user; the bytes of its file lie in {@code cv_files} under {@code cvId}. Neither export carries it:
 * it holds the name and the contacts of the user.
 */
@Document(CvDocument.COLLECTION)
public record CvDocument(
        @Id String id,
        String cvId,
        String fileName,
        String format,
        int size,
        String sha256,
        Instant uploadedAt,
        ExtractDocument extract,
        @Nullable ReviewDocument review,
        @Version @Nullable Long version) {

    public static final String COLLECTION = "cv";

    /** The collection holds this one document, so two CVs cannot appear. */
    public static final String ID = "cv";

    public static CvDocument from(Cv cv) {
        return new CvDocument(
                ID,
                cv.cvId(),
                cv.fileName(),
                Keys.of(cv.format()),
                cv.size(),
                cv.sha256(),
                cv.uploadedAt(),
                ExtractDocument.from(cv.extract()),
                cv.review() == null ? null : ReviewDocument.from(Objects.requireNonNull(cv.review())),
                cv.version());
    }

    public Cv toDomain() {
        return new Cv(
                cvId,
                fileName,
                Keys.parse(CvFormat.class, format),
                size,
                sha256,
                uploadedAt,
                extract.toDomain(),
                review == null ? null : review.toDomain(),
                version);
    }

    /**
     * The general recommendations on the upload.
     *
     * @param runId absent when the agent wrote them
     */
    record ReviewDocument(
            Instant at,
            String by,
            String model,
            String language,
            @Nullable String runId,
            List<RecommendationDocument> recommendations) {

        static ReviewDocument from(CvReview review) {
            return new ReviewDocument(
                    review.at(),
                    Keys.of(review.by()),
                    review.model(),
                    review.language().key(),
                    review.runId(),
                    review.recommendations().stream()
                            .map(RecommendationDocument::from)
                            .toList());
        }

        CvReview toDomain() {
            return new CvReview(
                    at,
                    Keys.parse(AdviceAuthor.class, by),
                    model,
                    MainLanguage.of(language),
                    runId,
                    recommendations.stream()
                            .map(RecommendationDocument::toDomain)
                            .toList());
        }
    }

    record RecommendationDocument(String area, String priority, String cvQuote, String problem, String suggestion) {

        static RecommendationDocument from(CvRecommendation recommendation) {
            return new RecommendationDocument(
                    Keys.of(recommendation.area()),
                    Keys.of(recommendation.priority()),
                    recommendation.cvQuote(),
                    recommendation.problem(),
                    recommendation.suggestion());
        }

        CvRecommendation toDomain() {
            return new CvRecommendation(
                    Keys.parse(CvArea.class, area),
                    Keys.parse(AdvicePriority.class, priority),
                    cvQuote,
                    problem,
                    suggestion);
        }
    }

    /** @param pages {@code null} for a .docx */
    record ExtractDocument(
            String text,
            @Nullable Integer pages,
            @Nullable List<Integer> pagesWithoutText,
            int unmapped,
            @Nullable List<FontDocument> fonts,
            int pictures,
            int columns,
            int tables,
            int textBoxes,
            @Nullable String header,
            @Nullable String footer,
            boolean copyProtected,
            @Nullable String language) {

        static ExtractDocument from(CvExtract extract) {
            return new ExtractDocument(
                    extract.text(),
                    extract.pages(),
                    extract.pagesWithoutText(),
                    extract.unmapped(),
                    extract.fonts().stream().map(FontDocument::from).toList(),
                    extract.pictures(),
                    extract.columns(),
                    extract.tables(),
                    extract.textBoxes(),
                    extract.header(),
                    extract.footer(),
                    extract.copyProtected(),
                    extract.language());
        }

        CvExtract toDomain() {
            return new CvExtract(
                    text,
                    pages,
                    pagesWithoutText == null ? List.of() : pagesWithoutText,
                    unmapped,
                    fonts == null
                            ? List.of()
                            : fonts.stream().map(FontDocument::toDomain).toList(),
                    pictures,
                    columns,
                    tables,
                    textBoxes,
                    header == null ? "" : header,
                    footer == null ? "" : footer,
                    copyProtected,
                    language);
        }
    }

    record FontDocument(String name, boolean embedded) {

        static FontDocument from(CvFont font) {
            return new FontDocument(font.name(), font.embedded());
        }

        CvFont toDomain() {
            return new CvFont(name, embedded);
        }
    }
}
