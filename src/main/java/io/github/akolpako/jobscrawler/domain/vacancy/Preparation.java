package io.github.akolpako.jobscrawler.domain.vacancy;

import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import io.github.akolpako.jobscrawler.domain.shared.Texts;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * Where the skill prepares the application to a vacancy. Paths are full paths on the user's
 * computer; the server never opens them. They go to the application when the vacancy is applied to.
 *
 * @param startedAt when the preparation started: the vacancy became {@link VacancyStatus#PREPARING}
 * @param notePath  {@code null} until the skill names the note
 * @param cvCheck   the last check of a {@code cv} file of {@code files}; {@code null} until the skill records one,
 *                  and again once that file left the files
 */
public record Preparation(
        Instant startedAt,
        @Nullable String notePath,
        List<FileRef> files,
        @Nullable CvCheck cvCheck) {

    public Preparation {
        Objects.requireNonNull(startedAt, "startedAt");
        if (notePath != null) {
            Texts.requireNonBlank(notePath, "notePath");
        }
        files = List.copyOf(files);
        if (cvCheck != null && !isCvFile(cvCheck.file(), files)) {
            throw new IllegalArgumentException(
                    "The CV check is of " + cvCheck.file() + ", not a cv file of the " + "preparation");
        }
    }

    /** A preparation without a check of its CV. */
    public Preparation(Instant startedAt, @Nullable String notePath, List<FileRef> files) {
        this(startedAt, notePath, files, null);
    }

    /** The preparation that starts at {@code now} with what the skill reported. */
    static Preparation start(PreparationChange change, Instant now) {
        return new Preparation(now, null, List.of()).with(change, now);
    }

    /**
     * The same preparation with what the skill reported at {@code now}. A new check replaces the stored one; without
     * one the stored check stays while its file stays a {@code cv} file, and is dropped once the files leave it out.
     *
     * @throws InvalidValueException when the new check is of a file that is not a {@code cv} file after the change
     */
    Preparation with(PreparationChange change, Instant now) {
        String newNotePath = change.notePath();
        List<FileRef> newFiles = change.files().isEmpty() ? files : change.files();
        CvCheck.Result reported = change.cvCheck();
        return new Preparation(
                startedAt,
                newNotePath == null ? notePath : newNotePath,
                newFiles,
                reported == null ? keptCheck(newFiles) : newCheck(reported, newFiles, now));
    }

    private @Nullable CvCheck keptCheck(List<FileRef> newFiles) {
        CvCheck stored = cvCheck;
        return stored != null && isCvFile(stored.file(), newFiles) ? stored : null;
    }

    private static CvCheck newCheck(CvCheck.Result reported, List<FileRef> newFiles, Instant now) {
        if (!isCvFile(reported.file(), newFiles)) {
            throw new InvalidValueException(VacancyRefusal.CV_FILE_UNKNOWN.with(
                    reported.file(),
                    newFiles.stream()
                            .filter(file -> file.kind() == FileRef.Kind.CV)
                            .map(FileRef::path)
                            .toList()
                            .toString()));
        }
        return new CvCheck(now, reported);
    }

    private static boolean isCvFile(String path, List<FileRef> files) {
        return files.stream()
                .anyMatch(file -> file.kind() == FileRef.Kind.CV && file.path().equals(path));
    }
}
