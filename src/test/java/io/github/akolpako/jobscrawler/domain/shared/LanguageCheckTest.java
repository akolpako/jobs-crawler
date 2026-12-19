package io.github.akolpako.jobscrawler.domain.shared;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.stream.Stream;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

class LanguageCheckTest {

    private static final String ENGLISH_BRIEF = """
            ## Summary
            Example Systems AG builds software for logistics and is based in Bern. The company has about 120 \
            employees, works with Scrum and offers two days of remote work.""";
    private static final String GERMAN_BRIEF = """
            ## Zusammenfassung
            Die Example Systems AG ist ein Anbieter von Software für die Logistik mit Sitz in Bern. Das \
            Unternehmen beschäftigt rund 120 Personen und arbeitet mit Scrum.""";
    private static final String RUSSIAN_BRIEF = """
            ## Кратко
            Example Systems AG разрабатывает программы для логистики, офис находится в Берне. В компании около \
            120 сотрудников, команды работают по Scrum.""";
    private static final String ENGLISH_SUMMARY =
            "Lead role with ownership of the architecture, but the office is in Zurich and there is no remote work.";
    private static final String TERSE_GERMAN_BRIEF_WITH_FIXED_PHRASES = """
            - Geschäft: Individualsoftware, Cloud-Beratung
            - Größe: not found
            - Entlassungen, Umstrukturierung: Not found
            - Bewertung: reviews not checked
            """;

    private static final String GERMAN_SUMMARY =
            "Gute Stelle mit viel Verantwortung für die Architektur, aber nur Büro in Zürich und kein Homeoffice.";
    private static final String RUSSIAN_SUMMARY =
            "Ведущая роль с ответственностью за архитектуру, но офис в Цюрихе и удалённой работы нет.";

    @Nested
    class AnotherLanguage {

        static Stream<Arguments> foreignTexts() {
            return Stream.of(
                    Arguments.of(MainLanguage.EN, GERMAN_BRIEF),
                    Arguments.of(MainLanguage.EN, GERMAN_SUMMARY),
                    Arguments.of(MainLanguage.EN, RUSSIAN_BRIEF),
                    Arguments.of(MainLanguage.EN, RUSSIAN_SUMMARY),
                    Arguments.of(MainLanguage.EN, "Team mit Fokus auf die Plattform"),
                    Arguments.of(MainLanguage.EN, """
                            L'entreprise développe des logiciels pour la logistique et emploie environ 120 \
                            personnes dans la région de Berne."""),
                    Arguments.of(MainLanguage.DE, ENGLISH_BRIEF),
                    Arguments.of(MainLanguage.DE, ENGLISH_SUMMARY),
                    Arguments.of(MainLanguage.DE, RUSSIAN_BRIEF),
                    Arguments.of(MainLanguage.DE, RUSSIAN_SUMMARY),
                    Arguments.of(MainLanguage.RU, ENGLISH_BRIEF),
                    Arguments.of(MainLanguage.RU, ENGLISH_SUMMARY),
                    Arguments.of(MainLanguage.RU, GERMAN_BRIEF),
                    Arguments.of(MainLanguage.RU, GERMAN_SUMMARY),
                    Arguments.of(MainLanguage.RU, "Senior role with Java, Kafka and Kubernetes"));
        }

        @ParameterizedTest
        @MethodSource("foreignTexts")
        void isClearlyNotIn_textInAnotherLanguage_isTrue(MainLanguage language, String text) {
            boolean foreign = LanguageCheck.isClearlyNotIn(text, language);

            assertThat(foreign).isTrue();
        }
    }

    @Nested
    class TheUsersLanguage {

        static Stream<Arguments> ownTexts() {
            return Stream.of(
                    Arguments.of(MainLanguage.EN, ENGLISH_BRIEF),
                    Arguments.of(MainLanguage.EN, ENGLISH_SUMMARY),
                    Arguments.of(MainLanguage.DE, GERMAN_BRIEF),
                    Arguments.of(MainLanguage.DE, GERMAN_SUMMARY),
                    Arguments.of(MainLanguage.DE, TERSE_GERMAN_BRIEF_WITH_FIXED_PHRASES),
                    Arguments.of(MainLanguage.RU, RUSSIAN_BRIEF),
                    Arguments.of(MainLanguage.RU, RUSSIAN_SUMMARY));
        }

        @ParameterizedTest
        @MethodSource("ownTexts")
        void isClearlyNotIn_textInTheUsersLanguage_isFalse(MainLanguage language, String text) {
            boolean foreign = LanguageCheck.isClearlyNotIn(text, language);

            assertThat(foreign).isFalse();
        }
    }

    @Nested
    class MixedText {

        static Stream<Arguments> mixedTexts() {
            return Stream.of(
                    Arguments.of(MainLanguage.EN, """
                            Example Systems AG runs the platform of the Verband für Logistik und Verkehr. Their page \
                            says: "Wir sind ein Team mit viel Erfahrung und suchen für die Plattform Verstärkung". \
                            Source: [Die Zukunft der Logistik in der Schweiz](https://example.com/artikel)."""),
                    Arguments.of(MainLanguage.EN, """
                            The posting asks for German in clear terms:
                            > Du sprichst Deutsch und arbeitest mit uns an der Plattform für die Kunden.
                            Everything else is in English."""),
                    Arguments.of(
                            MainLanguage.EN,
                            "Backend role in the team Informatik und Digitalisierung of the Amt für Verkehr."),
                    Arguments.of(MainLanguage.DE, """
                            Senior-Rolle mit viel Cloud Native Engineering, Team of Teams und Ownership für die \
                            Plattform."""),
                    Arguments.of(MainLanguage.DE, """
                            Die Seite wirbt mit „the best place to build the future of logistics for all of us“ und \
                            nennt zwei Tage Homeoffice."""),
                    Arguments.of(MainLanguage.RU, """
                            Example Systems AG пишет на сайте: „Wir sind ein Team mit viel Erfahrung“. Офис в Берне, \
                            два дня в неделю из дома."""),
                    Arguments.of(
                            MainLanguage.RU,
                            "Хороший стек: Java, Spring Boot, Kafka, Kubernetes, AWS, Terraform, PostgreSQL."));
        }

        @ParameterizedTest
        @MethodSource("mixedTexts")
        void isClearlyNotIn_namesQuotesAndTermsOfAnotherLanguage_isFalse(MainLanguage language, String text) {
            boolean foreign = LanguageCheck.isClearlyNotIn(text, language);

            assertThat(foreign).isFalse();
        }
    }

    @Nested
    class TooShortToTell {

        @ParameterizedTest
        @EnumSource(MainLanguage.class)
        void isClearlyNotIn_emptyText_isFalse(MainLanguage language) {
            boolean foreign = LanguageCheck.isClearlyNotIn("", language);

            assertThat(foreign).isFalse();
        }

        @ParameterizedTest
        @ValueSource(strings = {"Fits", "Java-Stelle mit Angular und Spring", "Senior Java Engineer, Bern, 80-100%"})
        void isClearlyNotIn_fewerThanThreeFunctionWordsOfAnotherLanguage_isFalse(String text) {
            boolean foreign = LanguageCheck.isClearlyNotIn(text, MainLanguage.EN);

            assertThat(foreign).isFalse();
        }

        @ParameterizedTest
        @ValueSource(strings = {"Fits", "Lead scope.", "Senior Java Engineer, Bern"})
        void isClearlyNotIn_fewerThanSixLatinWordsForARussianReader_isFalse(String text) {
            boolean foreign = LanguageCheck.isClearlyNotIn(text, MainLanguage.RU);

            assertThat(foreign).isFalse();
        }
    }
}
