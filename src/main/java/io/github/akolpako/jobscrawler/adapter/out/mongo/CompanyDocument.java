package io.github.akolpako.jobscrawler.adapter.out.mongo;

import io.github.akolpako.jobscrawler.domain.company.Company;
import io.github.akolpako.jobscrawler.domain.company.Company.Block;
import io.github.akolpako.jobscrawler.domain.company.Company.Brief;
import io.github.akolpako.jobscrawler.domain.company.Company.Briefs;
import io.github.akolpako.jobscrawler.domain.company.Company.EmployerRating;
import io.github.akolpako.jobscrawler.domain.company.Company.InterviewStyle;
import io.github.akolpako.jobscrawler.domain.company.Company.RedFlag;
import io.github.akolpako.jobscrawler.domain.company.Company.Target;
import io.github.akolpako.jobscrawler.domain.company.Company.WebPage;
import io.github.akolpako.jobscrawler.domain.company.CompanyLogo;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;

/**
 * Dates are ISO strings: {@code 2026-11-14} for days, {@code 2026-03} for the month of a red flag. A BSON date would
 * carry a time and a zone nobody gave.
 *
 * @param id      {@code null} only in a {@code config} archive, whose companies are stored with new ids
 * @param nameKey {@link Company#nameKey()}, unique; {@code null} in a {@code config} archive and before versioning until the
 *                startup sets it
 * @param watch   present when the company is on the watch list; written empty, the {@code until} and
 *                {@code reason} of older documents are not read
 * @param logo    absent until a logo was stored or refused, in a {@code config} archive and in documents stored
 *                before logos; the picture itself is in {@code company_logos}
 * @param version the optimistic lock version; {@code null} in a {@code config} archive and before versioning
 *                until the startup sets it
 */
@Document(CompanyDocument.COLLECTION)
public record CompanyDocument(
        @Id @Nullable String id,
        String name,
        @Nullable String nameKey,
        @Nullable List<String> aliases,
        @Nullable BlockDocument blocked,
        @Nullable WatchDocument watch,
        @Nullable TargetDocument target,
        @Nullable String interviewStyle,
        @Nullable List<RedFlagDocument> redFlags,
        @Nullable RatingDocument rating,
        @Nullable BriefsDocument brief,
        @Nullable String reapplyAfter,
        @Nullable LogoDocument logo,
        @Version @Nullable Long version) {

    public static final String COLLECTION = "companies";

    /** @param id {@code null} for a company of a {@code config} archive */
    public static CompanyDocument from(Company company, @Nullable String id) {
        Block blocked = company.blocked();
        Target target = company.target();
        EmployerRating rating = company.rating();
        LocalDate reapplyAfter = company.reapplyAfter();
        return new CompanyDocument(
                id,
                company.name(),
                company.nameKey(),
                company.aliases(),
                blocked == null ? null : new BlockDocument(blocked.reason()),
                company.watched() ? new WatchDocument() : null,
                target == null ? null : new TargetDocument(target.city(), target.careersUrl()),
                Keys.of(company.interviewStyle()),
                company.redFlags().stream().map(RedFlagDocument::from).toList(),
                rating == null ? null : new RatingDocument(rating.value(), rating.reviews(), rating.source()),
                BriefsDocument.from(company.brief()),
                reapplyAfter == null ? null : reapplyAfter.toString(),
                LogoDocument.from(company.logo()),
                company.version());
    }

    /** Lists, the interview style and the briefs may be left out of an archive; they read as empty and unknown. */
    public Company toDomain() {
        BriefsDocument briefs = brief;
        LogoDocument stored = logo;
        return toDomain(
                id,
                briefs == null ? Briefs.NONE : briefs.toDomain(),
                stored == null ? CompanyLogo.NONE : stored.toDomain(),
                version);
    }

    /**
     * The company as a {@code config} archive carries it: without its id, which is assigned anew, briefs and logo.
     */
    public Company toConfig() {
        return toDomain(null, Briefs.NONE, CompanyLogo.NONE, null);
    }

    private Company toDomain(
            @Nullable String companyId, Briefs briefs, CompanyLogo storedLogo, @Nullable Long storedVersion) {
        BlockDocument block = blocked;
        TargetDocument targeted = target;
        String style = interviewStyle;
        List<RedFlagDocument> flags = redFlags;
        RatingDocument rated = rating;
        String after = reapplyAfter;
        return new Company(
                companyId,
                name,
                aliases == null ? List.of() : aliases,
                block == null ? null : new Block(block.reason()),
                watch != null,
                targeted == null ? null : new Target(targeted.city(), targeted.careersUrl()),
                style == null ? InterviewStyle.UNKNOWN : Keys.parse(InterviewStyle.class, style),
                flags == null
                        ? List.of()
                        : flags.stream().map(RedFlagDocument::toDomain).toList(),
                rated == null ? null : new EmployerRating(rated.value(), rated.reviews(), rated.source()),
                briefs,
                after == null ? null : LocalDate.parse(after),
                storedLogo,
                storedVersion);
    }

    record BlockDocument(String reason) {}

    /**
     * @param state  {@code stored}, {@code refused} or {@code not_found}
     * @param link   the link the picture came from, or the one refused; absent when not found
     * @param reason    only when refused
     * @param temporary only when refused for a while only; absent reads as a final refusal
     * @param attempts  only when refused; absent reads as one
     */
    record LogoDocument(
            String state,
            @Nullable String link,
            @Nullable String reason,
            Instant at,
            @Nullable Boolean temporary,
            @Nullable Integer attempts) {

        private static final String STORED = "stored";
        private static final String REFUSED = "refused";
        private static final String NOT_FOUND = "not_found";

        static @Nullable LogoDocument from(CompanyLogo logo) {
            return switch (logo) {
                case CompanyLogo.None none -> null;
                case CompanyLogo.NotFound notFound ->
                    new LogoDocument(NOT_FOUND, null, null, notFound.at(), null, null);
                case CompanyLogo.Stored stored ->
                    new LogoDocument(STORED, stored.from(), null, stored.at(), null, null);
                case CompanyLogo.Refused refused ->
                    new LogoDocument(
                            REFUSED,
                            refused.link(),
                            refused.reason(),
                            refused.at(),
                            refused.temporary() ? Boolean.TRUE : null,
                            refused.attempts());
            };
        }

        CompanyLogo toDomain() {
            Instant when = Objects.requireNonNull(at, "logo.at");
            return switch (Objects.requireNonNull(state, "logo.state")) {
                case STORED -> new CompanyLogo.Stored(Objects.requireNonNull(link, "logo.link"), when);
                case NOT_FOUND -> new CompanyLogo.NotFound(when);
                case REFUSED ->
                    new CompanyLogo.Refused(
                            Objects.requireNonNull(link, "logo.link"),
                            Objects.requireNonNull(reason, "logo.reason"),
                            when,
                            Boolean.TRUE.equals(temporary),
                            attempts == null ? 1 : attempts);
                default -> throw new IllegalArgumentException("Unknown logo state '" + state + "'");
            };
        }
    }

    record WatchDocument() {}

    record TargetDocument(@Nullable String city, @Nullable String careersUrl) {}

    record RedFlagDocument(String fact, String source, String date) {

        static RedFlagDocument from(RedFlag flag) {
            return new RedFlagDocument(flag.fact(), flag.source(), flag.date().toString());
        }

        RedFlag toDomain() {
            return new RedFlag(fact, source, YearMonth.parse(Objects.requireNonNull(date, "date")));
        }
    }

    record RatingDocument(double value, @Nullable Integer reviews, String source) {}

    /** Stored as {@code brief.short} and {@code brief.full}: {@code short} is a Java keyword. */
    record BriefsDocument(
            @Field("short") @Nullable BriefDocument shortBrief,
            @Field("full") @Nullable BriefDocument fullBrief) {

        static BriefsDocument from(Briefs briefs) {
            return new BriefsDocument(BriefDocument.from(briefs.shortBrief()), BriefDocument.from(briefs.fullBrief()));
        }

        Briefs toDomain() {
            BriefDocument shortOne = shortBrief;
            BriefDocument fullOne = fullBrief;
            return new Briefs(
                    shortOne == null ? null : shortOne.toDomain(), fullOne == null ? null : fullOne.toDomain());
        }
    }

    /**
     * @param sources           {@code null} for a brief without them, those written before they were kept included
     * @param searchSuggestions {@code null} as {@code sources}
     */
    record BriefDocument(
            String text,
            String checkedAt,
            @Nullable List<PageDocument> sources,
            @Nullable List<String> searchSuggestions) {

        static @Nullable BriefDocument from(@Nullable Brief brief) {
            return brief == null
                    ? null
                    : new BriefDocument(
                            brief.text(),
                            brief.checkedAt().toString(),
                            brief.sources().isEmpty()
                                    ? null
                                    : brief.sources().stream()
                                            .map(page -> new PageDocument(page.url(), page.title()))
                                            .toList(),
                            brief.searchSuggestions().isEmpty() ? null : brief.searchSuggestions());
        }

        Brief toDomain() {
            List<PageDocument> pages = sources;
            List<String> suggestions = searchSuggestions;
            return new Brief(
                    text,
                    LocalDate.parse(Objects.requireNonNull(checkedAt, "checkedAt")),
                    pages == null
                            ? List.of()
                            : pages.stream()
                                    .map(page -> new WebPage(page.url(), page.title()))
                                    .toList(),
                    suggestions == null ? List.of() : suggestions);
        }
    }

    record PageDocument(String url, @Nullable String title) {}
}
