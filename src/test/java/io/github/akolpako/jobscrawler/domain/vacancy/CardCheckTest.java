package io.github.akolpako.jobscrawler.domain.vacancy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.domain.evaluation.CardVerdict;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria;
import io.github.akolpako.jobscrawler.domain.evaluation.RuleBreach;
import io.github.akolpako.jobscrawler.domain.fixture.CriteriaFixture;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyFixture;
import io.github.akolpako.jobscrawler.domain.place.CityPlaces;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class CardCheckTest {

    private static final Criteria CRITERIA = CriteriaFixture.create().build();
    private static final String ROLE = "Frontend Developer (Angular) Junior";
    private static final Vacancy CARD = VacancyFixture.create()
            .withRole(ROLE)
            .withCompany(null, "Example Labs AG")
            .withCity("Zug, Switzerland")
            .withAttrs(new Attrs(null, null, null, "de: Fluent", "Hybrid", "Full-time"))
            .discovered()
            .build();

    private static CardVerdict rejectedBy(RuleBreach... rules) {
        return new CardVerdict(CardVerdict.Answer.REJECT, List.of(rules));
    }

    private static CardVerdict checked(CardVerdict verdict) {
        return CardCheck.checked(CARD, ROLE, verdict, CRITERIA, CityPlaces.UNRECOGNISED);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {"Frontend Developer", "frontend  developer", "Hybrid", "Full-time", "Example Labs", "Switzerland"
            })
    void reject_quoteOnCard_stands(String quote) {
        CardVerdict verdict = rejectedBy(new RuleBreach("role", quote, "Frontend role"));

        assertThat(checked(verdict)).isEqualTo(verdict);
    }

    @Test
    void reject_quoteFromACityThatGetsNoPlace_waitsForText() {
        CardVerdict verdict = rejectedBy(new RuleBreach("role", "Switzerland", "Frontend role"));

        CardVerdict checked =
                CardCheck.checked(CARD, ROLE, verdict, CRITERIA, new CityPlaces.NoPlace("zug switzerland"));

        assertThat(checked).isEqualTo(CardVerdict.LATER);
    }

    @Test
    void reject_noQuoteOnCard_waitsForText() {
        assertThat(checked(rejectedBy(new RuleBreach("language", "German required"))))
                .isEqualTo(CardVerdict.LATER);
    }

    @Test
    void reject_quoteFromSiteLanguages_waitsForText() {
        assertThat(checked(rejectedBy(new RuleBreach("language", "de: Fluent"))))
                .isEqualTo(CardVerdict.LATER);
    }

    @Test
    void reject_withoutQuote_waitsForText() {
        assertThat(checked(rejectedBy(new RuleBreach("role", null)))).isEqualTo(CardVerdict.LATER);
    }

    @Test
    void reject_keepsOnlyRulesShownOnCard() {
        RuleBreach shown = new RuleBreach("level", "Junior", "Junior");

        assertThat(checked(rejectedBy(new RuleBreach("language", "Deutsch C1"), shown)))
                .isEqualTo(rejectedBy(shown));
    }

    @ParameterizedTest
    @ValueSource(strings = {"office", "salary"})
    void reject_ruleWithoutFail_doesNotCount(String criterion) {
        assertThat(checked(rejectedBy(new RuleBreach(criterion, "Hybrid")))).isEqualTo(CardVerdict.LATER);
    }

    @Test
    void download_isTakenAsGiven() {
        assertThat(checked(CardVerdict.DOWNLOAD)).isEqualTo(CardVerdict.DOWNLOAD);
    }

    @Test
    void roleOfAnotherCard_isRefused() {
        assertThatThrownBy(() -> CardCheck.checked(
                        CARD, "Backend Engineer", CardVerdict.LATER, CRITERIA, CityPlaces.UNRECOGNISED))
                .isInstanceOf(InvalidValueException.class);
    }
}
