package io.github.akolpako.jobscrawler.adapter.in.mcp.company;

import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpKeys;
import io.github.akolpako.jobscrawler.domain.company.Company;
import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * A company with its briefs.
 *
 * @param blocked    the reason the user blocked it; {@code null} unless blocked
 * @param shortBrief {@code null} until the rating step writes one
 * @param fullBrief  {@code null} until an application is prepared
 * @param logo       {@code stored} when the server holds the company's logo; {@code null} otherwise
 * @param logoRefused only in the answer of {@code company_save_logo}: why the logo given was not taken
 * @param logoNote    only in the answer of {@code company_save_logo} for a company that had a logo: that it stays
 *                    and why
 * @param language    only in the answer of {@code company_get}: the user's main language the agent writes the full
 *                    brief in
 */
public record CompanyView(
        String id,
        String name,
        List<String> aliases,
        @Nullable String blocked,
        boolean watch,
        @Nullable TargetView target,
        String interviewStyle,
        List<RedFlagView> redFlags,
        @Nullable EmployerRatingView rating,
        @Nullable BriefView shortBrief,
        @Nullable BriefView fullBrief,
        @Nullable LocalDate reapplyAfter,
        @Nullable String logo,
        @Nullable String logoRefused,
        @Nullable String logoNote,
        @Nullable String language) {

    private static final String STORED = "stored";

    public static CompanyView from(Company company, LocalDate today) {
        return of(company, today, LogoAnswer.NONE, null);
    }

    /** The answer of {@code company_get}, which tells the agent the language to write the full brief in. */
    static CompanyView withLanguage(Company company, LocalDate today, MainLanguage language) {
        return of(company, today, LogoAnswer.NONE, language.key());
    }

    /** The answer of {@code company_save_logo}. */
    static CompanyView from(Company company, LocalDate today, LogoAnswer logo) {
        return of(company, today, logo, null);
    }

    private static CompanyView of(Company company, LocalDate today, LogoAnswer logo, @Nullable String language) {
        Company.Block blocked = company.blocked();
        return new CompanyView(
                Objects.requireNonNull(company.id(), "stored company has no id"),
                company.name(),
                company.aliases(),
                blocked == null ? null : blocked.reason(),
                company.watched(),
                TargetView.from(company.target()),
                McpKeys.of(company.interviewStyle()),
                company.redFlags().stream().map(RedFlagView::from).toList(),
                EmployerRatingView.from(company.rating()),
                BriefView.from(company.brief().shortBrief(), today),
                BriefView.from(company.brief().fullBrief(), today),
                company.reapplyAfter(),
                company.logo().stored() ? STORED : null,
                logo.refused(),
                logo.note(),
                language);
    }
}
