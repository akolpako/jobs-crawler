package io.github.akolpako.jobscrawler.domain.fixture;

import io.github.akolpako.jobscrawler.domain.cv.CvExtract;
import io.github.akolpako.jobscrawler.domain.cv.CvFont;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** What the server read from a one-page PDF CV of a made-up person in English. */
public final class CvExtractFixture {

    private String text = "Alex Example\nSenior Java Engineer at Example Systems AG\n";
    private @Nullable Integer pages = 1;
    private List<Integer> pagesWithoutText = List.of();
    private List<CvFont> fonts = List.of(new CvFont("Helvetica", false));
    private String header = "";
    private String footer = "";
    private int unmapped;
    private int pictures;
    private int columns = 1;
    private int tables;
    private int textBoxes;
    private boolean copyProtected;
    private @Nullable String language = "en";

    private CvExtractFixture() {}

    public static CvExtractFixture create() {
        return new CvExtractFixture();
    }

    public CvExtractFixture withText(String text) {
        this.text = text;
        return this;
    }

    public CvExtractFixture withPages(int pages, List<Integer> pagesWithoutText) {
        this.pages = pages;
        this.pagesWithoutText = pagesWithoutText;
        return this;
    }

    /** As of a .docx: no pages, fonts Word substitutes. */
    public CvExtractFixture asDocx() {
        this.pages = null;
        this.pagesWithoutText = List.of();
        this.fonts = List.of(new CvFont("Calibri", true));
        return this;
    }

    public CvExtractFixture withHeader(String header) {
        this.header = header;
        return this;
    }

    public CvExtractFixture withFooter(String footer) {
        this.footer = footer;
        return this;
    }

    public CvExtractFixture withUnmapped(int unmapped) {
        this.unmapped = unmapped;
        return this;
    }

    public CvExtractFixture withPictures(int pictures) {
        this.pictures = pictures;
        return this;
    }

    public CvExtractFixture withFonts(List<CvFont> fonts) {
        this.fonts = fonts;
        return this;
    }

    public CvExtractFixture withLayout(int columns, int tables, int textBoxes) {
        this.columns = columns;
        this.tables = tables;
        this.textBoxes = textBoxes;
        return this;
    }

    public CvExtractFixture copyProtected() {
        this.copyProtected = true;
        return this;
    }

    public CvExtractFixture withLanguage(@Nullable String language) {
        this.language = language;
        return this;
    }

    public CvExtract build() {
        return new CvExtract(
                text,
                pages,
                pagesWithoutText,
                unmapped,
                fonts,
                pictures,
                columns,
                tables,
                textBoxes,
                header,
                footer,
                copyProtected,
                language);
    }
}
