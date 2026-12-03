package io.github.akolpako.jobscrawler.domain.vacancy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.domain.fixture.CvCheckFixture;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class PreparationTest {

    private static final Instant STARTED_AT = Instant.parse("2026-11-14T08:00:00Z");
    private static final Instant NOW = Instant.parse("2026-11-15T09:00:00Z");
    private static final String NOTE = "/Users/me/Documents/applications/Example AG/Example AG.md";
    private static final FileRef CV = CvCheckFixture.CV;
    private static final FileRef OTHER_CV =
            new FileRef(FileRef.Kind.CV, "/Users/me/Documents/applications/Example AG/CV_Andrea_Muster_short.pdf");
    private static final FileRef LETTER =
            new FileRef(FileRef.Kind.LETTER, "/Users/me/Documents/applications/Example AG/Motivationsschreiben.pdf");
    private static final CvCheck STORED = CvCheckFixture.parsed().build();

    private static Preparation checked() {
        return new Preparation(STARTED_AT, NOTE, List.of(CV), STORED);
    }

    @Nested
    class NewCheck {

        @Test
        void ofACvFile_replacesTheStoredOneStampedNow() {
            CvCheck.Result reported = CvCheckFixture.wordsOnly().result();

            Preparation changed = checked().with(new PreparationChange(null, List.of(), reported), NOW);

            assertThat(changed)
                    .isEqualTo(new Preparation(
                            STARTED_AT,
                            NOTE,
                            List.of(CV),
                            CvCheckFixture.wordsOnly().withCheckedAt(NOW).build()));
        }

        @Test
        void ofACvFileGivenInTheSameCall_isKept() {
            CvCheck.Result reported =
                    CvCheckFixture.parsed().withFile(OTHER_CV.path()).result();

            Preparation changed = checked().with(new PreparationChange(null, List.of(OTHER_CV, LETTER), reported), NOW);

            assertThat(changed.cvCheck())
                    .isEqualTo(CvCheckFixture.parsed()
                            .withFile(OTHER_CV.path())
                            .withCheckedAt(NOW)
                            .build());
        }

        @Test
        void ofACvFileWithSpacesAroundItsPath_isKept() {
            FileRef spaced = new FileRef(FileRef.Kind.CV, " " + CV.path() + " ");
            CvCheck.Result reported =
                    CvCheckFixture.parsed().withFile(spaced.path()).result();

            Preparation changed = checked().with(new PreparationChange(null, List.of(spaced), reported), NOW);

            assertThat(changed.cvCheck())
                    .isEqualTo(CvCheckFixture.parsed()
                            .withFile(spaced.path())
                            .withCheckedAt(NOW)
                            .build());
        }

        @Test
        void ofTheStrippedPathOfACvFileWithSpaces_throwsInvalidValue() {
            FileRef spaced = new FileRef(FileRef.Kind.CV, " " + CV.path() + " ");
            CvCheck.Result reported = CvCheckFixture.parsed().result();

            assertThatThrownBy(() -> checked().with(new PreparationChange(null, List.of(spaced), reported), NOW))
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessageContaining("is not a cv file of the preparation");
        }

        @Test
        void ofALetter_throwsInvalidValue() {
            Preparation preparation = new Preparation(STARTED_AT, NOTE, List.of(CV, LETTER));
            CvCheck.Result reported =
                    CvCheckFixture.parsed().withFile(LETTER.path()).result();

            assertThatThrownBy(() -> preparation.with(new PreparationChange(null, List.of(), reported), NOW))
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessageContaining("is not a cv file of the preparation");
        }

        @Test
        void ofAFileTheNewFilesLeaveOut_throwsInvalidValue() {
            CvCheck.Result reported = CvCheckFixture.parsed().result();

            assertThatThrownBy(() -> checked().with(new PreparationChange(null, List.of(OTHER_CV), reported), NOW))
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessageContaining(CV.path());
        }

        @Test
        void onStart_isStampedNow() {
            Preparation started = Preparation.start(
                    new PreparationChange(
                            NOTE, List.of(CV), CvCheckFixture.parsed().result()),
                    NOW);

            assertThat(started)
                    .isEqualTo(new Preparation(
                            NOW,
                            NOTE,
                            List.of(CV),
                            CvCheckFixture.parsed().withCheckedAt(NOW).build()));
        }
    }

    @Nested
    class NoNewCheck {

        @Test
        void sameFiles_keepsTheStoredOne() {
            Preparation changed = checked().with(PreparationChange.paths(null, List.of()), NOW);

            assertThat(changed.cvCheck()).isEqualTo(STORED);
        }

        @Test
        void filesStillHoldingTheCv_keepsTheStoredOne() {
            Preparation changed = checked().with(PreparationChange.paths(null, List.of(CV, LETTER)), NOW);

            assertThat(changed.cvCheck()).isEqualTo(STORED);
        }

        @Test
        void filesWithoutTheCv_dropsIt() {
            Preparation changed = checked().with(PreparationChange.paths(null, List.of(OTHER_CV, LETTER)), NOW);

            assertThat(changed).isEqualTo(new Preparation(STARTED_AT, NOTE, List.of(OTHER_CV, LETTER)));
        }

        @Test
        void sameFileAsAnotherKind_dropsIt() {
            FileRef sameAsOther = new FileRef(FileRef.Kind.OTHER, CV.path());

            Preparation changed = checked().with(PreparationChange.paths(null, List.of(sameAsOther)), NOW);

            assertThat(changed.cvCheck()).isNull();
        }
    }

    @Test
    void checkOfAFileNotAmongItsCvFiles_throwsIllegalArgument() {
        List<FileRef> files = List.of(LETTER);

        assertThatThrownBy(() -> new Preparation(STARTED_AT, NOTE, files, STORED))
                .isExactlyInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("not a cv file");
    }
}
