package io.github.akolpako.jobscrawler.domain.duplicate;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.domain.fixture.PostingFixture;
import java.util.List;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class PostingReaderTest {

    @Nested
    class Title {

        @ParameterizedTest
        @CsvSource(
                delimiter = '|',
                value = {
                    "Java Engineer (m/w/d) 80-100%      | java engineer",
                    "Java Engineer m/f/d 100%           | java engineer",
                    "Ingénieur Java h/f                 | ingenieur java",
                    "Java Engineer f / m / x            | java engineer",
                    "Java Engineer (a)                  | java engineer",
                    "Java Engineer (all genders)        | java engineer",
                    "Engineer (Senior) Java             | engineer senior java",
                    "C/C++ Engineer                     | c c engineer"
                })
        void words_dressingGoesBracketsStay(String role, String expected) {
            var words = PostingReader.titleWords(role);

            assertThat(words)
                    .containsExactlyElementsOf(
                            List.of(expected.split(" ")).stream().distinct().toList());
        }

        @Test
        void levels_areTheLevelWordsOfTheTitle() {
            Posting posting = PostingFixture.create()
                    .withRole("Sr. Java Engineer, Team Lead")
                    .build();

            assertThat(posting.levels()).containsExactlyInAnyOrder("sr", "lead");
        }

        @Test
        void levels_levelWordsOfTheSettings() {
            PostingReader reader = new PostingReader(new DuplicateWords(List.of("Meister"), List.of("Job ID")));

            Posting posting = reader.read(
                    "Senior Java Meister", "", PostingFixture.create().build().place());

            assertThat(posting.levels()).containsExactly("meister");
        }
    }

    @Nested
    class References {

        @ParameterizedTest
        @CsvSource(
                delimiter = '|',
                value = {
                    "Apply now. Job ID: 12345.                 | 12345",
                    "Referenznummer AB-1234                    | AB1234",
                    "Ref. 4711 – Zürich                        | 4711",
                    "Réf. : JR_2026_77                         | JR202677",
                    "job-id #R-889                             | R889",
                    "Requisition ID 778899                     | 778899",
                    "Ref. Number: 925427KS                     | 925427KS",
                    "Ref. Number : 925427KS                    | 925427KS",
                    "Reference Number 2026-41                  | 202641"
                })
        void number_followsALabel(String text, String expected) {
            Posting posting = PostingFixture.create().withText(text).build();

            assertThat(posting.references()).containsExactly(expected);
        }

        @ParameterizedTest
        @CsvSource(
                delimiter = '|',
                value = {
                    "Referenzen: auf Anfrage",
                    "Job ID: available on request",
                    "Our reference projects since 2020",
                    "No label 12345"
                })
        void none_withoutLabelOrDigit(String text) {
            Posting posting = PostingFixture.create().withText(text).build();

            assertThat(posting.references()).isEmpty();
        }

        @Test
        void noLabels_findNoNumber() {
            PostingReader reader = new PostingReader(new DuplicateWords(List.of("senior"), List.of()));

            Posting posting = reader.read(
                    "Java Engineer",
                    "Job ID: 12345, call 044 123 45 67",
                    PostingFixture.create().build().place());

            assertThat(posting.references()).isEmpty();
        }

        @Test
        void longestLabelFirst_takesTheWholeLabel() {
            Posting posting =
                    PostingFixture.create().withText("Referenznummer: 2026-15").build();

            assertThat(posting.references()).containsExactly("202615");
        }
    }
}
