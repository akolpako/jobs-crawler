package io.github.akolpako.jobscrawler.application.cv;

import io.github.akolpako.jobscrawler.application.port.in.cv.AdviseCvUseCase;
import io.github.akolpako.jobscrawler.application.port.in.cv.CvFile;
import io.github.akolpako.jobscrawler.application.port.in.cv.CvMissingException;
import io.github.akolpako.jobscrawler.application.port.in.cv.ManageCvUseCase;
import io.github.akolpako.jobscrawler.application.port.out.cv.CvFileStore;
import io.github.akolpako.jobscrawler.application.port.out.cv.CvFitRepository;
import io.github.akolpako.jobscrawler.application.port.out.cv.CvReader;
import io.github.akolpako.jobscrawler.application.port.out.cv.CvRepository;
import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.domain.cv.Cv;
import io.github.akolpako.jobscrawler.domain.cv.CvUpload;
import io.github.akolpako.jobscrawler.domain.cv.ReadFile;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Stores the CV so that an instance failing halfway through a replacement leaves at most a file nobody points to,
 * never a record pointing to no file: the file is written first, the record second, and only the file the record held
 * when it was read is deleted after, with the recommendations for vacancies on it. A new file starts its general
 * recommendations when a call is possible. The log names a CV by its {@code cvId}, format and size only: the text and the
 * name of the file may hold the name of a person.
 */
public class CvService implements ManageCvUseCase {

    /** A younger file nobody points to may belong to an upload still being saved. */
    static final Duration ORPHAN_AGE = Duration.ofMinutes(15);

    private static final Logger log = LoggerFactory.getLogger(CvService.class);

    private final CvRepository records;
    private final CvFileStore files;
    private final CvFitRepository fits;
    private final CvReader reader;
    private final AdviseCvUseCase advice;
    private final Clock clock;

    public CvService(CvStorage storage, CvReader reader, AdviseCvUseCase advice, Clock clock) {
        this.records = storage.records();
        this.files = storage.files();
        this.fits = storage.fits();
        this.reader = reader;
        this.advice = advice;
        this.clock = clock;
    }

    @Override
    public Optional<Cv> cv() {
        return records.find();
    }

    @Override
    public Cv upload(CvUpload upload, @Nullable Long version) {
        ReadFile read = reader.read(upload.bytes());
        Optional<Cv> current = records.find();
        if (current.isPresent() && current.get().isSameFile(upload)) {
            return current.get();
        }
        Instant now = clock.instant();
        String cvId = UUID.randomUUID().toString();
        files.insert(cvId, upload.bytes(), now);
        Cv stored = saveOrDropFile(Cv.uploaded(cvId, upload, read, now, version));
        log.info("CV {} stored: {}, {} bytes", cvId, read.format(), upload.size());
        current.ifPresent(replaced -> {
            files.delete(replaced.cvId());
            fits.deleteOfCv(replaced.cvId());
        });
        deleteOrphans(now);
        advice.startAfterUpload();
        return stored;
    }

    @Override
    public void delete(long version) {
        require();
        Cv deleted = records.delete(version);
        files.delete(deleted.cvId());
        fits.deleteAll();
        log.info("CV {} deleted", deleted.cvId());
        deleteOrphans(clock.instant());
    }

    @Override
    public Cv require() {
        return records.find().orElseThrow(CvMissingException::new);
    }

    @Override
    public CvFile file() {
        Cv cv = require();
        byte[] bytes = files.find(cv.cvId()).orElseThrow(CvMissingException::new);
        return new CvFile(cv.fileName(), cv.format(), bytes);
    }

    private Cv saveOrDropFile(Cv cv) {
        try {
            return records.save(cv);
        } catch (ConcurrentUpdateException e) {
            files.delete(cv.cvId());
            throw e;
        }
    }

    private void deleteOrphans(Instant now) {
        String keep = records.find().map(Cv::cvId).orElse(null);
        long deleted = files.deleteOrphans(keep, now.minus(ORPHAN_AGE));
        long fitsDeleted = fits.deleteOrphans(keep, now.minus(ORPHAN_AGE));
        if (fitsDeleted > 0) {
            log.info("Deleted {} recommendations for vacancies on replaced CVs", fitsDeleted);
        }
        if (deleted > 0) {
            log.info("Deleted {} files of CVs nobody points to", deleted);
        }
    }
}
