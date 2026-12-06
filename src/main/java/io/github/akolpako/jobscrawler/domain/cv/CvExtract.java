package io.github.akolpako.jobscrawler.domain.cv;

import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * What the server read from the file at upload, as a parser of an applicant tracking system would read it. It is
 * stored with the upload and never read again: a new field needs the file uploaded again.
 *
 * @param text             the text in the order of the file, at most {@link #MAX_TEXT} characters
 * @param pages            {@code null} for a .docx, which has no pages
 * @param pagesWithoutText the numbers, from 1, of the pages without a visible character
 * @param unmapped         characters that stand for no letter: the replacement character, private use and control
 *     characters, as glyphs without a Unicode mapping come out
 * @param columns          1, or more when the text is laid out in columns
 * @param tables           0 for a PDF, where a table cannot be told from text
 * @param header           the text repeated at the top of the pages; empty when none
 * @param footer           the text repeated at the bottom of the pages; empty when none
 * @param copyProtected    the PDF forbids extracting its text
 * @param language         {@code null} when the text is too short or in none of the languages the server tells
 */
public record CvExtract(
        String text,
        @Nullable Integer pages,
        List<Integer> pagesWithoutText,
        int unmapped,
        List<CvFont> fonts,
        int pictures,
        int columns,
        int tables,
        int textBoxes,
        String header,
        String footer,
        boolean copyProtected,
        @Nullable String language) {

    public static final int MAX_TEXT = 60_000;

    public CvExtract {
        Objects.requireNonNull(text, "text");
        if (text.length() > MAX_TEXT) {
            text = text.substring(0, MAX_TEXT);
        }
        pagesWithoutText = List.copyOf(pagesWithoutText);
        fonts = List.copyOf(fonts);
        Objects.requireNonNull(header, "header");
        Objects.requireNonNull(footer, "footer");
    }

    /** The words of the text: runs of characters between white space. */
    public int words() {
        String trimmed = text.strip();
        return trimmed.isEmpty() ? 0 : trimmed.split("\\s+").length;
    }
}
