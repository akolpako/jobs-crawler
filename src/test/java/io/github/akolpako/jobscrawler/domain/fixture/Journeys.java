package io.github.akolpako.jobscrawler.domain.fixture;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import org.jspecify.annotations.Nullable;

/**
 * Starts {@link Journey journeys}, each on a card of its own: {@code journey-1}, {@code journey-2} and so on. One per
 * test instance, so a test gets the same external ids alone and in the whole suite.
 */
public final class Journeys {

    private int cards;

    /** A card stored at {@code at}: discovered, or title rejected when the role contains {@value Journey#FAIL_WORD}. */
    public Journey discovered(String role, @Nullable String companyId, @Nullable String company, Instant at) {
        cards++;
        VacancyCardFixture card = VacancyCardFixture.create()
                .withExternalId("journey-" + cards)
                .withRole(role)
                .withPostedAt(LocalDate.ofInstant(at, ZoneOffset.UTC));
        if (company != null) {
            card.withCompany(company);
        }
        return Journey.discovered(card.build(), companyId, at);
    }

    public Journey discovered(Instant at) {
        return discovered("Senior Software Engineer", "company-1", "Example AG", at);
    }
}
