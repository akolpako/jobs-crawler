package io.github.akolpako.jobscrawler.domain.vacancy;

import org.jspecify.annotations.Nullable;

/**
 * Structured facts a source publishes next to the text. Every field is optional; strings are kept as the source
 * writes them, without a vocabulary shared by the sources.
 *
 * @param salaryFrom     yearly, in the currency of the posting
 * @param salaryTo       yearly, in the currency of the posting
 * @param currency       ISO 4217 code of the salary, present exactly when a salary is; an adapter whose site does
 *                       not name the currency gives the one its site pays in
 * @param language       working or required languages as the source states them, for example
 *                       {@code de: Native language, en: Fluent}
 * @param workplace      on-site, hybrid or remote, as the source states it
 * @param employmentType for example {@code Full-time}; {@code null} when the source does not give one or gives it
 *                       as a number without a known meaning
 */
public record Attrs(
        @Nullable Integer salaryFrom,
        @Nullable Integer salaryTo,
        @Nullable String currency,
        @Nullable String language,
        @Nullable String workplace,
        @Nullable String employmentType) {

    public static final Attrs NONE = new Attrs(null, null, null, null, null, null);

    public Attrs {
        boolean salary = salaryFrom != null || salaryTo != null;
        if (currency != null && !salary) {
            throw new IllegalArgumentException("A currency " + currency + " without a salary");
        }
        if (currency == null && salary) {
            throw new IllegalArgumentException("A salary without a currency");
        }
    }

    /**
     * These facts with each missing one taken from {@code other}; a fact already known is never replaced. The salary
     * and its currency are one fact: they come together from here or together from {@code other}.
     */
    public Attrs orElse(Attrs other) {
        Attrs pay = hasSalary() ? this : other;
        return new Attrs(
                pay.salaryFrom,
                pay.salaryTo,
                pay.currency,
                language == null ? other.language : language,
                workplace == null ? other.workplace : workplace,
                employmentType == null ? other.employmentType : employmentType);
    }

    private boolean hasSalary() {
        return salaryFrom != null || salaryTo != null;
    }
}
