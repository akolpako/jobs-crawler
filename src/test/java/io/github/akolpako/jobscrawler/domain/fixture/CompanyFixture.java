package io.github.akolpako.jobscrawler.domain.fixture;

import io.github.akolpako.jobscrawler.domain.company.Company;
import io.github.akolpako.jobscrawler.domain.company.Company.Block;
import io.github.akolpako.jobscrawler.domain.company.Company.Briefs;
import io.github.akolpako.jobscrawler.domain.company.Company.EmployerRating;
import io.github.akolpako.jobscrawler.domain.company.Company.InterviewStyle;
import io.github.akolpako.jobscrawler.domain.company.Company.RedFlag;
import io.github.akolpako.jobscrawler.domain.company.Company.Target;
import io.github.akolpako.jobscrawler.domain.company.CompanyLogo;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.jspecify.annotations.Nullable;

public final class CompanyFixture {

    private @Nullable String id = "company-1";
    private String name = "Example Post AG";
    private List<String> aliases = List.of();
    private @Nullable Block blocked;
    private boolean watched;
    private @Nullable Target target;
    private InterviewStyle interviewStyle = InterviewStyle.UNKNOWN;
    private List<RedFlag> redFlags = List.of();
    private @Nullable EmployerRating rating;
    private Briefs brief = Briefs.NONE;
    private @Nullable LocalDate reapplyAfter;
    private CompanyLogo logo = CompanyLogo.NONE;
    private @Nullable Long version = 0L;

    private CompanyFixture() {}

    public static CompanyFixture create() {
        return new CompanyFixture();
    }

    /** A company not stored yet. */
    public CompanyFixture unsaved() {
        this.id = null;
        this.version = null;
        return this;
    }

    public CompanyFixture withId(String id) {
        this.id = id;
        return this;
    }

    /** The stored version; {@code 0} unless set, {@code null} when {@link #unsaved()}. */
    public CompanyFixture withVersion(@Nullable Long version) {
        this.version = version;
        return this;
    }

    public CompanyFixture withName(String name) {
        this.name = name;
        return this;
    }

    public CompanyFixture withAliases(String... aliases) {
        this.aliases = List.of(aliases);
        return this;
    }

    public CompanyFixture withBlocked(String reason) {
        this.blocked = new Block(reason);
        return this;
    }

    public CompanyFixture withWatch() {
        this.watched = true;
        return this;
    }

    public CompanyFixture withTarget(@Nullable String city, @Nullable String careersUrl) {
        this.target = new Target(city, careersUrl);
        return this;
    }

    public CompanyFixture withInterviewStyle(InterviewStyle interviewStyle) {
        this.interviewStyle = interviewStyle;
        return this;
    }

    public CompanyFixture withRedFlags(RedFlag... redFlags) {
        this.redFlags = List.of(redFlags);
        return this;
    }

    public CompanyFixture withRating(double value, @Nullable Integer reviews, String source) {
        this.rating = new EmployerRating(value, reviews, source);
        return this;
    }

    public CompanyFixture withBrief(Briefs brief) {
        this.brief = brief;
        return this;
    }

    public CompanyFixture withReapplyAfter(LocalDate reapplyAfter) {
        this.reapplyAfter = reapplyAfter;
        return this;
    }

    /** The server holds a logo downloaded from {@code from}. */
    public CompanyFixture withLogoStored(String from, Instant at) {
        this.logo = new CompanyLogo.Stored(from, at);
        return this;
    }

    /** {@code link} gave no logo, for {@code reason}. */
    public CompanyFixture withLogoRefused(String link, String reason, Instant at) {
        this.logo = new CompanyLogo.Refused(link, reason, at);
        return this;
    }

    /** {@code link} failed for a while only, {@code attempts} times. */
    public CompanyFixture withLogoFailing(String link, int attempts, Instant at) {
        this.logo = new CompanyLogo.Refused(link, "answered HTTP 503", at, true, attempts);
        return this;
    }

    /** The logo agent found neither the company's site nor a logo. */
    public CompanyFixture withLogoNotFound(Instant at) {
        this.logo = new CompanyLogo.NotFound(at);
        return this;
    }

    public Company build() {
        return new Company(
                id,
                name,
                aliases,
                blocked,
                watched,
                target,
                interviewStyle,
                redFlags,
                rating,
                brief,
                reapplyAfter,
                logo,
                version);
    }
}
