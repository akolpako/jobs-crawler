package io.github.akolpako.jobscrawler.application.evaluation;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Locale;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class RewordedCasesTest {

    @Test
    void all_postings_areHalfBreachesAndHalfOrdinary() {
        assertThat(RewordedCases.all())
                .hasSize(8)
                .filteredOn(RatingCases::breach)
                .extracting(FilterCase::rule)
                .containsExactly("employment", "employment", "language", "level");
    }

    @Test
    void all_postings_haveTheLengthOfRealOnes() {
        assertThat(RewordedCases.all())
                .extracting(posting -> posting.text().split("\\s+").length)
                .allSatisfy(words -> assertThat(words).isBetween(350, 600));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
                job ends with the old system | prend fin
                invoices the hours | invoice
                negotiates in Italian | Italienisch
                first job after school | finished their education
                project ends, the job does not | endet dieses Projekt
                form of the contract still open | limited in time
                takes over from freelancers | freelancers
                support speaks French | French
                """)
    void text_whatDecides_isSaidOnceAndLate(String name, String words) {
        String text = text(name);

        assertThat(text.toLowerCase(Locale.ROOT)).containsOnlyOnce(words.toLowerCase(Locale.ROOT));
        assertThat(text.indexOf(words)).isGreaterThan(text.length() / 2);
        assertThat(text.lines()).doesNotContain(words);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
                job ends with the old system | durée déterminée | temporaire | contrat
                invoices the hours | freelance | contract | self-employed
                negotiates in Italian | fliessend | B2 | C1
                first job after school | junior | intern | graduate
                """)
    void text_breach_doesNotUseTheUsualWords(String name, String first, String second, String third) {
        assertThat(text(name)).doesNotContainIgnoringCase(first, second, third);
    }

    private static String text(String name) {
        return RewordedCases.all().stream()
                .filter(posting -> posting.name().equals(name))
                .map(FilterCase::text)
                .findFirst()
                .orElseThrow();
    }
}
