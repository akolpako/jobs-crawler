package io.github.akolpako.jobscrawler.domain.duplicate;

import static io.github.akolpako.jobscrawler.domain.fixture.PostingFixture.words;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.domain.fixture.PlaceFixture;
import io.github.akolpako.jobscrawler.domain.fixture.PostingFixture;
import io.github.akolpako.jobscrawler.domain.place.PlaceRelation;
import io.github.akolpako.jobscrawler.domain.place.PlaceTree;
import java.util.List;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class PairSignalsTest {

    private static final String BERN = "place-bern";

    private static final PlaceTree TREE = new PlaceTree(
            List.of(
                    PlaceFixture.country().build(),
                    PlaceFixture.region().build(),
                    PlaceFixture.city().build(),
                    PlaceFixture.city()
                            .withId(PlaceFixture.ZURICH)
                            .withName("Zürich")
                            .withParentId(PlaceFixture.SWITZERLAND)
                            .build(),
                    PlaceFixture.city()
                            .withId(BERN)
                            .withName("Bern")
                            .withParentId(PlaceFixture.SWITZERLAND)
                            .build()),
            List.of());

    private static PairSignals between(PostingFixture one, PostingFixture other) {
        return PairSignals.between(one.build(), other.build(), TREE);
    }

    @Test
    void oneVacancyOnTwoSites_givesStrongSignals() {
        PairSignals signals = between(
                PostingFixture.create(),
                PostingFixture.create()
                        .withRole("Senior Java Engineer (m/w/d) 80-100%")
                        .withText("Bank AG, Zürich " + words(1, 200) + "\nSeniority level: Mid-Senior level"));

        assertThat(signals)
                .isEqualTo(new PairSignals(
                        new TextOverlap(1, 198.0 / 201, 198.0 / 201, 200, 203),
                        TitleMatch.SAME,
                        false,
                        PlaceRelation.SAME,
                        ReferenceMatch.NONE));
    }

    @Test
    void firstPartOfAPendingSpelling_givesTheSamePlace() {
        PairSignals signals =
                between(PostingFixture.create(), PostingFixture.create().pendingIn("Zurich, Zurich, Switzerland"));

        assertThat(signals.place()).isEqualTo(PlaceRelation.SAME);
    }

    @Test
    void anotherCity_isDifferent() {
        PairSignals signals =
                between(PostingFixture.create(), PostingFixture.create().resolvedIn("Bern", BERN));

        assertThat(signals.place()).isEqualTo(PlaceRelation.DIFFERENT);
    }

    @Nested
    class Title {

        @ParameterizedTest
        @CsvSource(
                delimiter = '|',
                value = {
                    "Senior Java Engineer     | Java Engineer Senior          | SAME",
                    "Senior Java Engineer     | Senior Java Engineer Payments | COMPATIBLE",
                    "Senior Java Engineer     | Senior Kotlin Engineer        | DIFFERENT"
                })
        void words_compareAsSets(String role, String otherRole, TitleMatch expected) {
            PairSignals signals = between(
                    PostingFixture.create().withRole(role),
                    PostingFixture.create().withRole(otherRole));

            assertThat(signals.title()).isEqualTo(expected);
        }

        @ParameterizedTest
        @CsvSource(
                delimiter = '|',
                value = {
                    "Java Engineer (Senior)   | Java Engineer (Junior)   | true",
                    "Senior Java Engineer     | Lead Java Engineer       | true",
                    "Senior Java Engineer     | Java Engineer            | false",
                    "Senior Java Engineer     | Sr Java Engineer         | true",
                    "Senior Lead Engineer     | Lead Senior Engineer     | false"
                })
        void levels_conflictOnlyWhenBothSayOne(String role, String otherRole, boolean expected) {
            PairSignals signals = between(
                    PostingFixture.create().withRole(role),
                    PostingFixture.create().withRole(otherRole));

            assertThat(signals.levelConflict()).isEqualTo(expected);
        }
    }

    @Nested
    class Reference {

        @ParameterizedTest
        @CsvSource(
                delimiter = '|',
                value = {
                    "Job ID: 4711 | Referenznummer 4711 | SAME",
                    "Job ID: 4711 | Job ID: 4712        | DIFFERS",
                    "Job ID: 4711 | no number           | NONE"
                })
        void numbers_compareOnlyWhenBothGiveOne(String text, String otherText, ReferenceMatch expected) {
            PairSignals signals = between(
                    PostingFixture.create().withText(text),
                    PostingFixture.create().withText(otherText));

            assertThat(signals.reference()).isEqualTo(expected);
        }

        @Test
        void differentNumbers_veto() {
            PairSignals signals = between(
                    PostingFixture.create().withText("Job ID: 1 " + words(1, 200)),
                    PostingFixture.create().withText("Job ID: 2 " + words(1, 200)));

            assertThat(signals.veto()).isTrue();
        }
    }
}
