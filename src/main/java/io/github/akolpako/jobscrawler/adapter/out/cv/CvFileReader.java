package io.github.akolpako.jobscrawler.adapter.out.cv;

import io.github.akolpako.jobscrawler.application.port.out.cv.CvReader;
import io.github.akolpako.jobscrawler.domain.cv.CvRefusal;
import io.github.akolpako.jobscrawler.domain.cv.ReadFile;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import org.springframework.stereotype.Component;

/**
 * Tells the format by the first bytes, never by the name or the type the browser sent: a PDF starts with
 * {@code %PDF-}, a .docx is a zip, and the .docx reader refuses a zip that is no Word document.
 */
@Component
class CvFileReader implements CvReader {

    private static final byte[] PDF = "%PDF-".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] ZIP = {'P', 'K', 3, 4};

    private final PdfCvReader pdf = new PdfCvReader();
    private final DocxCvReader docx = new DocxCvReader();

    @Override
    public ReadFile read(byte[] bytes) {
        if (startsWith(bytes, PDF)) {
            return pdf.read(bytes);
        }
        if (startsWith(bytes, ZIP)) {
            return docx.read(bytes);
        }
        throw new InvalidValueException(CvRefusal.FORMAT_UNSUPPORTED.with());
    }

    private static boolean startsWith(byte[] bytes, byte[] prefix) {
        return bytes.length >= prefix.length && Arrays.equals(bytes, 0, prefix.length, prefix, 0, prefix.length);
    }
}
