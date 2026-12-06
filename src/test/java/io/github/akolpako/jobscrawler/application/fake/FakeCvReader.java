package io.github.akolpako.jobscrawler.application.fake;

import io.github.akolpako.jobscrawler.application.port.out.cv.CvReader;
import io.github.akolpako.jobscrawler.domain.cv.CvFormat;
import io.github.akolpako.jobscrawler.domain.cv.CvRefusal;
import io.github.akolpako.jobscrawler.domain.cv.ReadFile;
import io.github.akolpako.jobscrawler.domain.fixture.CvExtractFixture;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.nio.charset.StandardCharsets;

/**
 * Reads any file as a PDF whose text is its bytes in UTF-8; a file starting with {@link #UNSUPPORTED} is refused as
 * a format the server does not read.
 */
public final class FakeCvReader implements CvReader {

    public static final String UNSUPPORTED = "{\\rtf1";

    @Override
    public ReadFile read(byte[] bytes) {
        String text = new String(bytes, StandardCharsets.UTF_8);
        if (text.startsWith(UNSUPPORTED)) {
            throw new InvalidValueException(CvRefusal.FORMAT_UNSUPPORTED.with());
        }
        return new ReadFile(
                CvFormat.PDF, CvExtractFixture.create().withText(text).build());
    }
}
