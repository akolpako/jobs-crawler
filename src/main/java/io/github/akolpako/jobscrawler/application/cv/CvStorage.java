package io.github.akolpako.jobscrawler.application.cv;

import io.github.akolpako.jobscrawler.application.port.out.cv.CvFileStore;
import io.github.akolpako.jobscrawler.application.port.out.cv.CvFitRepository;
import io.github.akolpako.jobscrawler.application.port.out.cv.CvRepository;
import java.util.Objects;

/** Where the CV lies: its record, the bytes of its file and the recommendations on it for vacancies. */
public record CvStorage(CvRepository records, CvFileStore files, CvFitRepository fits) {

    public CvStorage {
        Objects.requireNonNull(records, "records");
        Objects.requireNonNull(files, "files");
        Objects.requireNonNull(fits, "fits");
    }
}
