package io.github.akolpako.jobscrawler.domain.vacancy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.domain.fixture.CvCheckFixture;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class PreparationTest {

    private static final Instant STARTED_AT = Instant.parse("2026-11-14T08:00:00Z");
    private static final String NOTE = "/Users/me/Documents/applications/Example AG/Example AG.md";
    private static final String MOVED_NOTE = "/Users/me/Documents/sent/Example AG/Example AG.md";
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
    class Relocated {

        @Test
        void noPaths_keepsEverything() {
            Preparation relocated = checked().relocated(null, List.of());

            assertThat(relocated).isEqualTo(checked());
        }

        @Test
        void newNote_replacesTheNoteAndKeepsTheCheck() {
            Preparation relocated = checked().relocated(MOVED_NOTE, List.of());

            assertThat(relocated).isEqualTo(new Preparation(STARTED_AT, MOVED_NOTE, List.of(CV), STORED));
        }

        @Test
        void filesStillHoldingTheCv_keepsTheCheck() {
            Preparation relocated = checked().relocated(null, List.of(CV, LETTER));

            assertThat(relocated.cvCheck()).isEqualTo(STORED);
        }

        @Test
        void filesWithoutTheCv_dropsTheCheck() {
            Preparation relocated = checked().relocated(null, List.of(OTHER_CV, LETTER));

            assertThat(relocated).isEqualTo(new Preparation(STARTED_AT, NOTE, List.of(OTHER_CV, LETTER)));
        }

        @Test
        void sameFileAsAnotherKind_dropsTheCheck() {
            FileRef sameAsOther = new FileRef(FileRef.Kind.OTHER, CV.path());

            Preparation relocated = checked().relocated(null, List.of(sameAsOther));

            assertThat(relocated.cvCheck()).isNull();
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
