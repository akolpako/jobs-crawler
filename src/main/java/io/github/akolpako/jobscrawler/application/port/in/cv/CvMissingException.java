package io.github.akolpako.jobscrawler.application.port.in.cv;

import io.github.akolpako.jobscrawler.domain.cv.CvRefusal;
import io.github.akolpako.jobscrawler.domain.shared.LocalizedException;

/** No CV is uploaded. */
public class CvMissingException extends LocalizedException {

    public CvMissingException() {
        super(CvRefusal.MISSING.with(), null);
    }
}
