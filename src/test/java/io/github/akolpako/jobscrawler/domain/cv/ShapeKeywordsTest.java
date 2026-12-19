package io.github.akolpako.jobscrawler.domain.cv;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class ShapeKeywordsTest {

    private static final String BODY = "\n- you build services in Java for the team and your role grows\n";

    @Nested
    class HeadingInCapitals {

        @ParameterizedTest
        @ValueSource(
                strings = {
                    "YOUR TASKS AND RESPONSIBILITIES",
                    "WHAT WE OFFER",
                    "YOUR ROLE",
                    "BENEFITS",
                    "ROLE",
                    "TASKS:",
                    "ABOUT YOUR ROLE:",
                    "BENEFITS –",
                    "OUR BENEFITS - AT A GLANCE",
                    "TOP 10 REASONS",
                    "2. REQUIREMENTS",
                    "TASKS & RESPONSIBILITIES",
                    "## YOUR PROFILE",
                    "YOUR PROFILE (MUST HAVE)",
                    "INTERESTED? APPLY NOW!",
                    "**BENEFITS**",
                    "DEINE AUFGABEN",
                    "AUFGABEN",
                    "ÜBER UNS",
                    "TÄTIGKEITEN:",
                    "IHRE QUALIFIKATIONEN & STÄRKEN",
                    "WIR HABEN SPAß",
                    "VOS MISSIONS",
                    "À PROPOS",
                    "PROFIL RECHERCHÉ :",
                    "¿QUÉ OFRECEMOS?",
                    "REQUISITOS"
                })
        void onItsLine_isNoKeyword(String heading) {
            assertThat(ShapeKeywords.of("We use AWS.\n" + heading + BODY)).containsExactly("AWS");
        }

        @ParameterizedTest
        @ValueSource(
                strings = {
                    "We grow fast. YOUR TASKS Build services with AWS.",
                    "We grow fast. DEINE AUFGABEN: Du baust Dienste mit AWS.",
                    "Join the team YOUR TASKS AND DUTIES include AWS.",
                    "We grow fast. AUFGABEN Du baust Dienste mit AWS.",
                    "BENEFITS Free fruit and AWS training.",
                    "Gute Stimmung. BENEFITS – Obst und AWS Schulungen.",
                    "**YOUR PROFILE** you know AWS."
                })
        void runIntoText_isNoKeyword(String text) {
            assertThat(ShapeKeywords.of(text)).containsExactly("AWS");
        }

        @Test
        void splitOverLines_isNoKeyword() {
            assertThat(ShapeKeywords.of("YOUR TASKS AND\r\nRESPONSIBILITIES\u2028- run AWS"))
                    .containsExactly("AWS");
        }

        @ParameterizedTest
        @ValueSource(
                strings = {
                    "ERFAHRUNG MIT AWS\nDu betreibst Dienste auf AWS.",
                    "ERFAHRUNG MIT AWS\n- AWS",
                    "AWS PROJECTS\nWe move data to AWS."
                })
        void abbreviationShownElsewhere_isKeyword(String text) {
            assertThat(ShapeKeywords.of(text)).containsExactly("AWS");
        }

        @Test
        void abbreviationOnlyInHeading_isNoKeyword() {
            assertThat(ShapeKeywords.of("ERFAHRUNG MIT SAP" + BODY)).isEmpty();
        }

        @Test
        void otherShapes_areKeywords() {
            assertThat(ShapeKeywords.of("DEINE TOOLS: PostgreSQL, Node.js\nERFAHRUNG MIT C# UND K8S" + BODY))
                    .containsExactly("PostgreSQL", "Node.js", "C#", "K8S");
        }

        @Test
        void headingWords_takeNoRoomOfTheLimit() {
            String headings = IntStream.range(0, ShapeKeywords.MAX)
                    .mapToObj(i -> "SECTION " + "X".repeat(i + 5))
                    .collect(Collectors.joining("\n"));

            assertThat(ShapeKeywords.of(headings + "\nWe use AWS.")).containsExactly("AWS");
        }
    }

    @Nested
    class Abbreviation {

        @ParameterizedTest
        @ValueSource(
                strings = {
                    "You know AWS, SQL and REST.",
                    "AWS, SQL, REST",
                    "AWS\nSQL\nREST",
                    "AWS / SQL / REST",
                    "AWS | SQL | REST",
                    "AWS & SQL - REST",
                    "- AWS\n- SQL\n- REST",
                    "AWS: three years\nSQL: daily\nREST – a plus",
                    "AWS knowledge. SQL Kenntnisse. REST Services.",
                    "We rest on AWS and SQL, then on REST."
                })
        void inTextOrList_isKeyword(String text) {
            assertThat(ShapeKeywords.of(text)).containsExactly("AWS", "SQL", "REST");
        }

        @Test
        void listOfItsOwnLine_isKeywords() {
            assertThat(ShapeKeywords.of("YOUR STACK\nAWS, GCP, SQL, CI/CD" + BODY))
                    .containsExactly("AWS", "GCP", "SQL", "CI", "CD");
        }

        @ParameterizedTest
        @ValueSource(
                strings = {
                    "We run SAP FIORI for our clients.",
                    "- SAP FIORI",
                    "SAP FIORI, daily",
                })
        void besideLongerOne_isKeyword(String text) {
            assertThat(ShapeKeywords.of(text)).containsExactly("SAP", "FIORI");
        }

        @ParameterizedTest
        @CsvSource(
                delimiter = '=',
                value = {
                    "- CISSP - CISM - CISA = CISSP CISM CISA",
                    "- HTML CSS JAVASCRIPT = HTML CSS JAVASCRIPT",
                    "You know CISSP - CISM - CISA. = CISSP CISM CISA",
                    "You know KAFKA & REDIS & AWS. = KAFKA REDIS AWS"
                })
        void severalNamesInTextOrList_areKeywords(String text, String names) {
            assertThat(ShapeKeywords.of(text)).containsExactly(names.split(" "));
        }

        @ParameterizedTest
        @ValueSource(strings = {"- COBOL", "We write COBOL here.", "COBOL, daily", "Stack:\nyears of COBOL"})
        void longWordInTextOrList_isKeyword(String text) {
            assertThat(ShapeKeywords.of(text)).containsExactly("COBOL");
        }
    }
}
