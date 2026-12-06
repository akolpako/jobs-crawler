package io.github.akolpako.jobscrawler.adapter.in.rest.cv;

import io.github.akolpako.jobscrawler.domain.cv.Cv;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * The text of the CV as the server's parser read it, in its order.
 *
 * @param pages            {@code null} for a .docx
 * @param pagesWithoutText numbers from 1 of the pages without a visible character
 */
record CvTextBody(String text, @Nullable Integer pages, List<Integer> pagesWithoutText) {

    static CvTextBody from(Cv cv) {
        return new CvTextBody(
                cv.extract().text(), cv.extract().pages(), cv.extract().pagesWithoutText());
    }
}
