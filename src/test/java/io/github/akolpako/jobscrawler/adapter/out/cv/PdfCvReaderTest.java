package io.github.akolpako.jobscrawler.adapter.out.cv;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.adapter.out.cv.TestPdfs.Run;
import io.github.akolpako.jobscrawler.domain.cv.CvExtract;
import io.github.akolpako.jobscrawler.domain.cv.CvFont;
import io.github.akolpako.jobscrawler.domain.cv.CvFormat;
import io.github.akolpako.jobscrawler.domain.cv.ReadFile;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;

class PdfCvReaderTest {

    private static final String SUMMARY =
            "Alex Example is a Java engineer with ten years of work on the payments of Example Systems AG";
    private static final List<Run> LEFT_COLUMN = List.of(
            new Run("Experience", 50, 100), new Run("Example Systems AG", 50, 120), new Run("Java engineer", 50, 140));
    private static final List<Run> RIGHT_COLUMN = List.of(
            new Run("Skills", 350, 100), new Run("Java, Kotlin", 350, 120), new Run("alex@example.com", 350, 140));

    private final CvFileReader reader = new CvFileReader();

    @Test
    void read_oneColumn_givesTextOfPdfInOneColumn() {
        ReadFile read = reader.read(TestPdfs.page(new Run(SUMMARY, 50, 100)));

        assertThat(read.format()).isEqualTo(CvFormat.PDF);
        assertThat(read.extract())
                .satisfies(extract -> assertThat(extract.text()).isEqualTo(SUMMARY + "\n"))
                .satisfies(extract -> assertThat(extract.pages()).isOne())
                .satisfies(extract -> assertThat(extract.columns()).isOne())
                .satisfies(extract -> assertThat(extract.language()).isEqualTo("en"));
    }

    @Test
    void read_twoColumns_findsTwoColumns() {
        CvExtract extract =
                reader.read(TestPdfs.page(runs(LEFT_COLUMN, RIGHT_COLUMN))).extract();

        assertThat(extract.columns()).isEqualTo(2);
    }

    @Test
    void read_fontNotEmbedded_saysSo() {
        CvExtract extract =
                reader.read(TestPdfs.page(new Run(SUMMARY, 50, 100))).extract();

        assertThat(extract.fonts()).containsExactly(new CvFont("Helvetica", false));
    }

    @Test
    void read_pageThatIsPicture_countsPictureAndPageWithoutText() {
        CvExtract extract = reader.read(TestPdfs.withPicturePage(SUMMARY)).extract();

        assertThat(extract.pages()).isEqualTo(2);
        assertThat(extract.pagesWithoutText()).containsExactly(2);
        assertThat(extract.pictures()).isOne();
    }

    @Test
    void read_ligature_givesLettersItStandsFor() {
        CvExtract extract = reader.read(TestPdfs.embedded("Proﬁcient in Java")).extract();

        assertThat(extract.text()).isEqualTo("Proficient in Java\n");
        assertThat(extract.unmapped()).isZero();
        assertThat(extract.fonts()).singleElement().extracting(CvFont::embedded).isEqualTo(true);
    }

    @Test
    void read_passwordToOpen_isRefusedAsEncrypted() {
        byte[] locked = TestPdfs.protectedPage(SUMMARY, "user-secret", true);

        assertThatThrownBy(() -> reader.read(locked))
                .isInstanceOf(InvalidValueException.class)
                .hasMessage("The PDF is locked with a password: save it without one");
    }

    @Test
    void read_copyForbidden_readsTextAndSaysProtected() {
        CvExtract extract =
                reader.read(TestPdfs.protectedPage(SUMMARY, "", false)).extract();

        assertThat(extract.copyProtected()).isTrue();
        assertThat(extract.text()).isEqualTo(SUMMARY + "\n");
    }

    @Test
    void read_headerOnTwoPages_findsHeader() {
        List<Run> page = List.of(new Run("Alex Example, CV", 50, 30), new Run(SUMMARY, 50, 300));

        CvExtract extract = reader.read(TestPdfs.pages(List.of(page, page))).extract();

        assertThat(extract.header()).isEqualTo("Alex Example, CV");
        assertThat(extract.footer()).isEmpty();
    }

    @Test
    void read_elevenPages_isRefused() {
        byte[] elevenPages = TestPdfs.pages(Collections.nCopies(11, List.of(new Run(SUMMARY, 50, 100))));

        assertThatThrownBy(() -> reader.read(elevenPages))
                .isInstanceOf(InvalidValueException.class)
                .hasMessage("The file has more pages than a CV: at most 10");
    }

    @Test
    void read_brokenPdf_isRefusedAsUnreadable() {
        byte[] broken = "%PDF-1.7 not a document".getBytes(java.nio.charset.StandardCharsets.US_ASCII);

        assertThatThrownBy(() -> reader.read(broken))
                .isInstanceOf(InvalidValueException.class)
                .hasMessage("The file cannot be read: save it again as PDF or .docx");
    }

    private static Run[] runs(List<Run> left, List<Run> right) {
        return java.util.stream.Stream.concat(left.stream(), right.stream()).toArray(Run[]::new);
    }
}
