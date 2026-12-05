package io.github.akolpako.jobscrawler.domain.evaluation;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class QuotesTest {

    private static final String TEXT = "Ihr Profil:\n  Sehr gute Deutsch\u00ADkenntnisse (C1)\u00A0\u2013 zwingend.\n"
            + "Erfahrung mit \u201EJava\u201C und \u201Ecloud\u2011native\u201C Systemen. We\u2019re hiring!";

    @ParameterizedTest
    @CsvSource(delimiter = '|', quoteCharacter = '~', textBlock = """
            Sehr gute Deutschkenntnisse (C1) - zwingend   | soft hyphen, nbsp, en dash
            sehr GUTE deutschkenntnisse                   | case
            Profil: Sehr gute                             | line break and indent
            "Java" und "cloud-native"                     | low-high quotes, non-breaking hyphen
            We're hiring                                  | typographic apostrophe
            Deutschkenntnisse (C1) — zwingend             | em dash for en dash
            """)
    void foundIn_quoteWrittenDifferently_found(String quote, String difference) {
        boolean found = Quotes.foundIn(quote, TEXT);

        assertThat(found).as(difference).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"Gute Französischkenntnisse", "Deutschkenntnisse (B2)", "Java und Kotlin"})
    void foundIn_quoteNotInText_notFound(String quote) {
        boolean found = Quotes.foundIn(quote, TEXT);

        assertThat(found).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "  ", "­"})
    void foundIn_blankQuote_notFound(String quote) {
        boolean found = Quotes.foundIn(quote, TEXT);

        assertThat(found).isFalse();
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "senior \"java\" engineer - payments",
                "  Senior\u00A0\u201EJava\u201C Engineer \u2014 Pay\u00ADments"
            })
    void same_roleWrittenDifferently_isSame(String given) {
        boolean same = Quotes.same(given, "Senior \u201cJava\u201d Engineer \u2013 Payments");

        assertThat(same).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "  ", "Senior Java Engineer", "Senior \"Java\" Engineer - Payments, Bern"})
    void same_otherOrBlankRole_isNotSame(String given) {
        boolean same = Quotes.same(given, "Senior \u201cJava\u201d Engineer \u2013 Payments");

        assertThat(same).isFalse();
    }
}
