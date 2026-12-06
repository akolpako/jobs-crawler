package io.github.akolpako.jobscrawler.application.port.out.cv;

import io.github.akolpako.jobscrawler.domain.cv.ReadFile;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;

/** Tells the format of an uploaded file by its content and reads its text and layout. */
public interface CvReader {

    /**
     * @throws InvalidValueException with a {@link io.github.akolpako.jobscrawler.domain.cv.CvRefusal} when the file is
     *     no PDF or .docx, is locked by a password, has too many pages or cannot be read within the limits
     */
    ReadFile read(byte[] bytes);
}
