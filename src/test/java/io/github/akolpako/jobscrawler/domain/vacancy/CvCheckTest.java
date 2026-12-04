package io.github.akolpako.jobscrawler.domain.vacancy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.domain.fixture.CvCheckFixture;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import java.util.Collections;
import java.util.List;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class CvCheckTest {

    private static final String WORD_OF_40 = "x".repeat(40);
    private static final String LINE_OF_120 = "y".repeat(120);

    private static List<String> words(int count) {
        return IntStream.rangeClosed(1, count).mapToObj(i -> "word" + i).toList();
    }

    @Nested
    class Gaps {

        @Test
        void repeatsIgnoringCase_keepsTheFirstSpelling() {
            CvCheck.Result result = CvCheckFixture.wordsOnly()
                    .withGaps(List.of("Kafka", " Terraform ", "kafka", "TERRAFORM", "On-call"))
                    .result();

            assertThat(result.gaps()).containsExactly("Kafka", "Terraform", "On-call");
        }

        @Test
        void thirtyAfterRepeatsDropped_areKept() {
            List<String> withRepeat =
                    Stream.concat(words(30).stream(), Stream.of("WORD1")).toList();

            CvCheck.Result result = CvCheckFixture.parsed().withGaps(withRepeat).result();

            assertThat(result.gaps()).hasSize(30);
        }

        @Test
        void wordOfFortyCharacters_isKept() {
            CvCheck.Result result =
                    CvCheckFixture.wordsOnly().withGaps(List.of(WORD_OF_40)).result();

            assertThat(result.gaps()).containsExactly(WORD_OF_40);
        }

        @Test
        void none_isEmpty() {
            CvCheck.Result result = CvCheckFixture.parsed().withGaps(List.of()).result();

            assertThat(result.gaps()).isEmpty();
        }
    }

    @Nested
    class Refused {

        static Stream<Arguments> wrongChecks() {
            return Stream.of(
                    Arguments.of("blank file", CvCheckFixture.parsed().withFile(" "), "cvCheck.file must not be blank"),
                    Arguments.of(
                            "blank gap",
                            CvCheckFixture.wordsOnly().withGaps(List.of("Kotlin", " ")),
                            "An entry of cvCheck.gaps must not be blank"),
                    Arguments.of(
                            "gap of 41",
                            CvCheckFixture.parsed().withGaps(List.of(WORD_OF_40 + "x")),
                            "longer than 40 characters"),
                    Arguments.of(
                            "31 gaps",
                            CvCheckFixture.wordsOnly().withGaps(words(31)),
                            "cvCheck.gaps holds 31 words, at most 30"),
                    Arguments.of(
                            "blank issue",
                            CvCheckFixture.parsed().withParseIssues(List.of("")),
                            "An entry of cvCheck.parseIssues must not be blank"),
                    Arguments.of(
                            "issue of 121",
                            CvCheckFixture.parsed().withParseIssues(List.of(LINE_OF_120 + "y")),
                            "longer than 120 characters"),
                    Arguments.of(
                            "11 issues",
                            CvCheckFixture.parsed().withParseIssues(Collections.nCopies(11, "The photo is skipped.")),
                            "cvCheck.parseIssues holds 11 lines, at most 10"));
        }

        @ParameterizedTest(name = "{0}")
        @MethodSource("wrongChecks")
        void wrongCheck_throwsInvalidValue(String name, CvCheckFixture check, String message) {
            assertThatThrownBy(check::result)
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessageContaining(message);
        }

        @Test
        void blankGap_inRussian_namesTheEntryInRussian() {
            assertThatThrownBy(CvCheckFixture.wordsOnly().withGaps(List.of(" "))::result)
                    .isInstanceOfSatisfying(
                            InvalidValueException.class,
                            e -> assertThat(e.message().in(MainLanguage.RU))
                                    .isEqualTo("Строка в cvCheck.gaps не может быть пустой"));
        }
    }

    @Test
    void tenIssuesOf120_areKept() {
        CvCheck.Result result = CvCheckFixture.parsed()
                .withParseIssues(Collections.nCopies(10, LINE_OF_120))
                .result();

        assertThat(result)
                .isInstanceOfSatisfying(
                        CvCheck.Parsed.class,
                        parsed -> assertThat(parsed.parseIssues()).hasSize(10));
    }

    @Test
    void file_isTheFileOfTheResultAsGiven() {
        CvCheck check = CvCheckFixture.wordsOnly().withFile(" /cv/CV.pdf ").build();

        assertThat(check.file()).isEqualTo(" /cv/CV.pdf ");
    }
}
