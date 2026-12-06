package io.github.akolpako.jobscrawler.adapter.out.cv;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.List;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.encryption.AccessPermission;
import org.apache.pdfbox.pdmodel.encryption.StandardProtectionPolicy;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.pdfbox.pdmodel.graphics.image.LosslessFactory;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;

/** PDF files of a made-up CV, written by PDFBox for the tests of the reader. */
final class TestPdfs {

    /** A run of text at a place on a page, {@code y} from the top. */
    record Run(String text, float x, float y) {}

    private static final PDRectangle A4 = PDRectangle.A4;
    private static final String LIBERATION = "/org/apache/pdfbox/resources/ttf/LiberationSans-Regular.ttf";

    private TestPdfs() {}

    /** Pages of runs in Helvetica, which the file does not embed. */
    static byte[] pages(List<List<Run>> pages) {
        try (PDDocument document = new PDDocument()) {
            PDFont font = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
            for (List<Run> runs : pages) {
                addPage(document, font, runs);
            }
            return bytes(document);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static byte[] page(Run... runs) {
        return pages(List.of(List.of(runs)));
    }

    /** One page in Liberation Sans embedded, so that ligature glyphs can be drawn. */
    static byte[] embedded(String text) {
        try (PDDocument document = new PDDocument();
                InputStream ttf = TestPdfs.class.getResourceAsStream(LIBERATION)) {
            PDFont font = PDType0Font.load(document, ttf);
            addPage(document, font, List.of(new Run(text, 50, 100)));
            return bytes(document);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** A page of text, then a page that is only a picture, as a scan is. */
    static byte[] withPicturePage(String text) {
        try (PDDocument document = new PDDocument()) {
            addPage(document, new PDType1Font(Standard14Fonts.FontName.HELVETICA), List.of(new Run(text, 50, 100)));
            PDPage page = new PDPage(A4);
            document.addPage(page);
            PDImageXObject image =
                    LosslessFactory.createFromImage(document, new BufferedImage(20, 20, BufferedImage.TYPE_INT_RGB));
            try (PDPageContentStream content = new PDPageContentStream(document, page)) {
                content.drawImage(image, 50, 50, 400, 600);
            }
            return bytes(document);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** One page protected by an owner password, opened by anyone, with the permissions given. */
    static byte[] protectedPage(String text, String userPassword, boolean canExtract) {
        try (PDDocument document = new PDDocument()) {
            addPage(document, new PDType1Font(Standard14Fonts.FontName.HELVETICA), List.of(new Run(text, 50, 100)));
            AccessPermission permission = new AccessPermission();
            permission.setCanExtractContent(canExtract);
            StandardProtectionPolicy policy = new StandardProtectionPolicy("owner-secret", userPassword, permission);
            policy.setEncryptionKeyLength(128);
            document.protect(policy);
            return bytes(document);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void addPage(PDDocument document, PDFont font, List<Run> runs) throws IOException {
        PDPage page = new PDPage(A4);
        document.addPage(page);
        try (PDPageContentStream content = new PDPageContentStream(document, page)) {
            for (Run run : runs) {
                content.beginText();
                content.setFont(font, 11);
                content.newLineAtOffset(run.x(), A4.getHeight() - run.y());
                content.showText(run.text());
                content.endText();
            }
        }
    }

    private static byte[] bytes(PDDocument document) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        document.save(out);
        return out.toByteArray();
    }
}
