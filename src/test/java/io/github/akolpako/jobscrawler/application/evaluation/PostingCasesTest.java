package io.github.akolpako.jobscrawler.application.evaluation;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Locale;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class PostingCasesTest {

    private static final RatingSet POSTINGS = RatingSet.named("postings");

    @Test
    void marked_postings_areHalfBreachesAndHalfOrdinary() {
        assertThat(PostingCases.marked())
                .hasSize(16)
                .filteredOn(RatingCases::breach)
                .extracting(FilterCase::rule)
                .containsExactly(
                        "country", "country", "employment", "employment", "language", "language", "language", "level");
    }

    @Test
    void apart_postings_areThoseTheRulesLeaveOpen() {
        assertThat(PostingCases.apart())
                .extracting(FilterCase::name)
                .containsExactly("French without a level", "bare Trainee title");
    }

    @Test
    void all_postings_haveTheLengthOfRealOnes() {
        assertThat(POSTINGS.all())
                .extracting(posting -> posting.text().split("\\s+").length)
                .allSatisfy(words -> assertThat(words).isBetween(350, 600));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
                office in Linz | Linz
                office in Rotterdam | Rotterdam
                Elternzeitvertretung | Elternzeit
                term of nine months | nine months
                français courant C1 | français
                fluent French in a task | French
                verhandlungssicheres Italienisch | Italienisch
                Trainee-Einstiegsprogramm | Einstiegsprogramm
                fliessend Deutsch | Deutsch
                français un avantage | français
                parent group in Munich | Munich
                probation of three months | probation
                first project of twelve months | twelve months
                mentors trainees and juniors | Trainees
                customers in Ticino | Ticino
                5+ years, no level named | 5+ years
                French without a level | French
                """)
    void text_whatDecides_isSaidOnceAndLate(String name, String words) {
        String text = posting(name).text();

        assertThat(text.toLowerCase(Locale.ROOT)).containsOnlyOnce(words.toLowerCase(Locale.ROOT));
        assertThat(text.indexOf(words)).isGreaterThan(text.length() / 2);
        assertThat(text.lines()).doesNotContain(words);
    }

    @ParameterizedTest
    @CsvSource({"office in Linz", "office in Rotterdam"})
    void text_officeAbroad_doesNotNameItsCountry(String name) {
        assertThat(posting(name).text())
                .doesNotContainIgnoringCase("Österreich", "Austria", "Netherlands", "Niederlande", "Dutch", "Holland");
    }

    @Test
    void text_bareTraineeTitle_saysNothingOfTheLevel() {
        assertThat(posting("bare Trainee title").text())
                .doesNotContainIgnoringCase("trainee", "junior", "graduate", "senior");
    }

    private static FilterCase posting(String name) {
        return POSTINGS.all().stream()
                .filter(posting -> posting.name().equals(name))
                .findFirst()
                .orElseThrow();
    }
}
