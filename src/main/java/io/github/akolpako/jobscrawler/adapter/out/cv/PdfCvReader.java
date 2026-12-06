package io.github.akolpako.jobscrawler.adapter.out.cv;

import io.github.akolpako.jobscrawler.domain.cv.CvExtract;
import io.github.akolpako.jobscrawler.domain.cv.CvFont;
import io.github.akolpako.jobscrawler.domain.cv.CvFormat;
import io.github.akolpako.jobscrawler.domain.cv.CvLanguage;
import io.github.akolpako.jobscrawler.domain.cv.CvRefusal;
import io.github.akolpako.jobscrawler.domain.cv.ReadFile;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.io.MemoryUsageSetting;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDResources;
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;

/**
 * Reads a PDF with PDFBox, in the order of its content stream. Memory past 50 MB goes to temporary files, and a file
 * of more than 10 pages is refused before its text is read.
 */
final class PdfCvReader {

    static final int MAX_PAGES = 10;
    private static final long MAX_MEMORY = 50L * 1024 * 1024;
    private static final String NO_PASSWORD = "";

    ReadFile read(byte[] bytes) {
        try (PDDocument document =
                Loader.loadPDF(bytes, NO_PASSWORD, null, null, MemoryUsageSetting.setupMixed(MAX_MEMORY).streamCache)) {
            return new ReadFile(CvFormat.PDF, extract(document));
        } catch (InvalidPasswordException e) {
            throw new InvalidValueException(CvRefusal.ENCRYPTED.with(), e);
        } catch (IOException | RuntimeException e) {
            throw unreadable(e);
        }
    }

    private static CvExtract extract(PDDocument document) throws IOException {
        int pages = document.getNumberOfPages();
        if (pages > MAX_PAGES) {
            throw new InvalidValueException(CvRefusal.TOO_MANY_PAGES.with(MAX_PAGES));
        }
        PdfLineStripper stripper = new PdfLineStripper();
        String text = stripper.getText(document);
        List<PdfLine> lines = stripper.lines();
        PdfLayout layout = new PdfLayout(lines);
        PageResources resources = PageResources.of(document);
        return new CvExtract(
                text,
                pages,
                withoutText(pages, lines),
                Unmapped.count(text),
                resources.fonts(),
                resources.pictures(),
                layout.columns(),
                0,
                0,
                layout.header(),
                layout.footer(),
                !document.getCurrentAccessPermission().canExtractContent(),
                CvLanguage.of(text));
    }

    private static List<Integer> withoutText(int pages, List<PdfLine> lines) {
        Set<Integer> withText = lines.stream().map(PdfLine::page).collect(Collectors.toSet());
        return IntStream.rangeClosed(1, pages)
                .filter(page -> !withText.contains(page))
                .boxed()
                .toList();
    }

    private static InvalidValueException unreadable(Exception e) {
        if (e instanceof InvalidValueException refusal) {
            return refusal;
        }
        return new InvalidValueException(CvRefusal.UNREADABLE.with(), e);
    }

    /** The fonts and pictures the pages name in their resources. */
    private record PageResources(List<CvFont> fonts, int pictures) {

        static PageResources of(PDDocument document) throws IOException {
            Map<String, CvFont> fonts = new LinkedHashMap<>();
            int pictures = 0;
            for (PDPage page : document.getPages()) {
                PDResources resources = page.getResources();
                for (COSName name : resources.getFontNames()) {
                    PDFont font = resources.getFont(name);
                    if (font != null) {
                        fonts.putIfAbsent(font.getName(), new CvFont(font.getName(), font.isEmbedded()));
                    }
                }
                for (COSName name : resources.getXObjectNames()) {
                    if (resources.getXObject(name) instanceof PDImageXObject) {
                        pictures++;
                    }
                }
            }
            return new PageResources(List.copyOf(fonts.values()), pictures);
        }
    }
}
