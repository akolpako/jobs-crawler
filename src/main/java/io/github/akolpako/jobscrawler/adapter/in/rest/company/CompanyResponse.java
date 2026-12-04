package io.github.akolpako.jobscrawler.adapter.in.rest.company;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ApiKeys;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.domain.company.Company;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * A company with its briefs.
 *
 * @param blocked      {@code null} unless the user blocked it
 * @param watch        the company is on the watch list
 * @param target       {@code null} unless the company is on the user's list of targets
 * @param rating       {@code null} until a brief found an employer rating
 * @param shortBrief   {@code null} until the rating step writes one
 * @param fullBrief    {@code null} until an application is prepared
 * @param reapplyAfter {@code null} when nothing holds back a new application
 * @param logo         the server holds the company's logo, which {@code GET /api/companies/{id}/logo} gives; without
 *                     one the UI shows the letters of the name
 * @param version      the version to send back with a change
 */
record CompanyResponse(
        String id,
        String name,
        List<String> aliases,
        @Nullable CompanyBlockBody blocked,
        boolean watch,
        @Nullable CompanyTargetBody target,
        @KeysOf(Company.InterviewStyle.class) String interviewStyle,
        List<RedFlagBody> redFlags,
        @Nullable EmployerRatingBody rating,
        @Nullable CompanyBriefBody shortBrief,
        @Nullable CompanyBriefBody fullBrief,
        @Nullable LocalDate reapplyAfter,
        boolean logo,
        long version) {

    static CompanyResponse from(Company company, LocalDate today) {
        Company.Block block = company.blocked();
        Company.Target target = company.target();
        Company.EmployerRating rating = company.rating();
        return new CompanyResponse(
                Objects.requireNonNull(company.id(), "stored company has no id"),
                company.name(),
                company.aliases(),
                block == null ? null : new CompanyBlockBody(block.reason()),
                company.watched(),
                target == null ? null : new CompanyTargetBody(target.city(), target.careersUrl()),
                ApiKeys.of(company.interviewStyle()),
                company.redFlags().stream().map(RedFlagBody::from).toList(),
                rating == null ? null : new EmployerRatingBody(rating.value(), rating.reviews(), rating.source()),
                CompanyBriefBody.from(company.brief().shortBrief(), today),
                CompanyBriefBody.from(company.brief().fullBrief(), today),
                company.reapplyAfter(),
                company.logo().stored(),
                Objects.requireNonNull(company.version(), "stored company has no version"));
    }
}
