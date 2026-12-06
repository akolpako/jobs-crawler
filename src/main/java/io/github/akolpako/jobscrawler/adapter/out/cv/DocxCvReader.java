package io.github.akolpako.jobscrawler.adapter.out.cv;

import io.github.akolpako.jobscrawler.domain.cv.CvExtract;
import io.github.akolpako.jobscrawler.domain.cv.CvFont;
import io.github.akolpako.jobscrawler.domain.cv.CvFormat;
import io.github.akolpako.jobscrawler.domain.cv.CvLanguage;
import io.github.akolpako.jobscrawler.domain.cv.CvRefusal;
import io.github.akolpako.jobscrawler.domain.cv.ReadFile;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

/**
 * Reads a .docx with the JDK: the body, the headers and footers, and the font table. A zip without the content types
 * and the body of a Word document is another format; Word substitutes a font it lacks, so every font counts as
 * embedded.
 */
final class DocxCvReader {

    static final String CONTENT_TYPES = "[Content_Types].xml";
    static final String DOCUMENT = "word/document.xml";
    static final String FONT_TABLE = "word/fontTable.xml";
    private static final Pattern HEADER = Pattern.compile("word/header\\d*\\.xml");
    private static final Pattern FOOTER = Pattern.compile("word/footer\\d*\\.xml");

    ReadFile read(byte[] bytes) {
        Map<String, byte[]> parts = DocxEntries.unpack(bytes, DocxCvReader::isWanted);
        byte[] document = parts.get(DOCUMENT);
        if (document == null || !parts.containsKey(CONTENT_TYPES)) {
            throw new InvalidValueException(CvRefusal.FORMAT_UNSUPPORTED.with());
        }
        DocxPart body = DocxPart.read(document);
        String text = body.text();
        return new ReadFile(
                CvFormat.DOCX,
                new CvExtract(
                        text,
                        null,
                        List.of(),
                        Unmapped.count(text),
                        fonts(parts.get(FONT_TABLE)),
                        body.pictures(),
                        body.columns(),
                        body.tables(),
                        body.textBoxes(),
                        textOf(parts, HEADER),
                        textOf(parts, FOOTER),
                        false,
                        CvLanguage.of(text)));
    }

    private static boolean isWanted(String name) {
        return name.equals(CONTENT_TYPES)
                || name.equals(DOCUMENT)
                || name.equals(FONT_TABLE)
                || HEADER.matcher(name).matches()
                || FOOTER.matcher(name).matches();
    }

    private static List<CvFont> fonts(byte @Nullable [] fontTable) {
        if (fontTable == null) {
            return List.of();
        }
        return DocxPart.read(fontTable).fonts().stream()
                .distinct()
                .map(name -> new CvFont(name, true))
                .toList();
    }

    private static String textOf(Map<String, byte[]> parts, Pattern names) {
        return parts.entrySet().stream()
                .filter(entry -> names.matcher(entry.getKey()).matches())
                .map(Map.Entry::getValue)
                .map(DocxPart::read)
                .map(DocxPart::text)
                .map(String::strip)
                .filter(Predicate.not(String::isEmpty))
                .distinct()
                .collect(Collectors.joining("\n"));
    }
}
