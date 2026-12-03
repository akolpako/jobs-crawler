package io.github.akolpako.jobscrawler.domain.fixture;

import io.github.akolpako.jobscrawler.domain.config.TitleRules;
import io.github.akolpako.jobscrawler.domain.vacancy.Attrs;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyCard;
import java.time.LocalDate;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** A card of jobs.ch; its role passes {@link #RULES}. */
public final class VacancyCardFixture {

    public static final String FAIL_WORD = "junior";
    /** Titles pass with {@code engineer} and fail with {@value #FAIL_WORD}. */
    public static final TitleRules RULES = new TitleRules(List.of("engineer"), List.of(FAIL_WORD), List.of());

    public static final String URL = "https://www.jobs.ch/en/vacancies/detail/0b3c8f4e-1d2a-4c5b-9e6f-7a8b9c0d1e2f/";

    private String source = "jobsch";
    private String externalId = "0b3c8f4e-1d2a-4c5b-9e6f-7a8b9c0d1e2f";
    private String url = URL;
    private String role = "Senior Software Engineer";
    private @Nullable String company = "Example AG";
    private @Nullable String city = "Bern";
    private @Nullable LocalDate postedAt = LocalDate.of(2026, 11, 13);
    private Attrs attrs = Attrs.NONE;
    private @Nullable String logoUrl;

    private VacancyCardFixture() {}

    public static VacancyCardFixture create() {
        return new VacancyCardFixture();
    }

    public VacancyCardFixture withSource(String source) {
        this.source = source;
        return this;
    }

    public VacancyCardFixture withExternalId(String externalId) {
        this.externalId = externalId;
        return this;
    }

    public VacancyCardFixture withUrl(String url) {
        this.url = url;
        return this;
    }

    public VacancyCardFixture withRole(String role) {
        this.role = role;
        return this;
    }

    public VacancyCardFixture withCompany(String company) {
        this.company = company;
        return this;
    }

    /** A posting that hides its employer. */
    public VacancyCardFixture withoutCompany() {
        this.company = null;
        return this;
    }

    public VacancyCardFixture withCity(String city) {
        this.city = city;
        return this;
    }

    public VacancyCardFixture withoutCity() {
        this.city = null;
        return this;
    }

    public VacancyCardFixture withPostedAt(LocalDate postedAt) {
        this.postedAt = postedAt;
        return this;
    }

    public VacancyCardFixture withoutPostedAt() {
        this.postedAt = null;
        return this;
    }

    public VacancyCardFixture withAttrs(Attrs attrs) {
        this.attrs = attrs;
        return this;
    }

    public VacancyCardFixture withLogoUrl(String logoUrl) {
        this.logoUrl = logoUrl;
        return this;
    }

    public VacancyCard build() {
        return new VacancyCard(source, externalId, url, role, company, city, postedAt, attrs, logoUrl);
    }
}
