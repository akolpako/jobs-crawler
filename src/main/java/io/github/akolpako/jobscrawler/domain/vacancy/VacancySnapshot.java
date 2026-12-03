package io.github.akolpako.jobscrawler.domain.vacancy;

import io.github.akolpako.jobscrawler.domain.evaluation.Evaluation;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * Everything stored about a vacancy, as a repository reads it back; {@link Vacancy#restore} checks it.
 *
 * @param companyId   {@code null} when the posting hides the employer
 * @param company     {@code null} when the source does not give one
 * @param city        {@code null} when the source does not give one
 * @param text        {@code null} until the text is downloaded
 * @param lease       {@code null} when the vacancy was never leased or the lease was released
 * @param translation see {@link Vacancy#translation()}
 * @param launchId    see {@link Vacancy#launchId()}
 * @param duplicateOf see {@link Vacancy#duplicateOf()}
 * @param placeIds    see {@link Vacancy#placeIds()}
 * @param watched     see {@link Vacancy#watched()}
 * @param version     the stored version; {@code null} only for a document stored before versions existed
 */
public record VacancySnapshot(
        String id,
        @Nullable String companyId,
        @Nullable String company,
        String role,
        @Nullable String city,
        List<SourceRef> sources,
        @Nullable String text,
        Attrs attrs,
        VacancyState state,
        Evaluation evaluation,
        List<StatusChange> history,
        List<DecisionNote> decisions,
        @Nullable Lease lease,
        @Nullable Translation translation,
        @Nullable String launchId,
        @Nullable DuplicateLink duplicateOf,
        List<String> placeIds,
        boolean watched,
        @Nullable Long version) {}
