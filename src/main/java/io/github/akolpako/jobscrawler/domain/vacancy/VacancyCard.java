package io.github.akolpako.jobscrawler.domain.vacancy;

import io.github.akolpako.jobscrawler.domain.shared.InvisibleChars;
import io.github.akolpako.jobscrawler.domain.shared.Texts;
import java.time.LocalDate;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * A vacancy as a source's search result shows it, before the text is downloaded. Role, company and city lose
 * {@linkplain InvisibleChars invisible characters}, so a zero-width space inside a word does not break title rules or
 * company matching.
 *
 * @param company  {@code null} when the posting hides the employer
 * @param city     {@code null} when the source does not give one, also when it writes the word {@code null} or
 *                 {@code undefined} in its place
 * @param postedAt first publication date; {@code null} when the source does not give one
 * @param attrs    {@link Attrs#NONE} when the source publishes none
 * @param logoUrl  the employer's logo the card shows; {@code null} when it shows none
 */
public record VacancyCard(
        String source,
        String externalId,
        String url,
        String role,
        @Nullable String company,
        @Nullable String city,
        @Nullable LocalDate postedAt,
        Attrs attrs,
        @Nullable String logoUrl) {

    public VacancyCard {
        Texts.requireNonBlank(source, "source");
        Texts.requireNonBlank(externalId, "externalId");
        Texts.requireNonBlank(url, "url");
        role = Texts.requireNonBlank(InvisibleChars.remove(Objects.requireNonNull(role, "role")), "role")
                .strip();
        company = InvisibleChars.removeToNull(company);
        city = Texts.factOrNull(InvisibleChars.removeToNull(city));
        Objects.requireNonNull(attrs, "attrs");
        logoUrl = Texts.blankToNull(logoUrl);
    }
}
