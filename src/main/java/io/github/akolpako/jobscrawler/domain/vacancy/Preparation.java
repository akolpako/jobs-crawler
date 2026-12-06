package io.github.akolpako.jobscrawler.domain.vacancy;

import io.github.akolpako.jobscrawler.domain.shared.Texts;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * Where an older version of the skill prepared the application to a vacancy; nothing starts one any more, and stored
 * ones are kept as they are. Paths are full paths on the user's computer; the server never opens them. They go to the
 * application when the vacancy is applied to.
 *
 * @param startedAt when the preparation started: the vacancy became {@link VacancyStatus#PREPARING}
 * @param notePath  {@code null} until the skill names the note
 * @param cvCheck   the last check of a {@code cv} file of {@code files}; {@code null} when the skill recorded none or
 *                  that file left the files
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

    /**
     * The same preparation at the paths its application took. A note path left {@code null} and empty files keep the
     * stored ones; the stored check stays while its file stays a {@code cv} file and is dropped once the files leave it
     * out.
     */
    Preparation relocated(@Nullable String newNotePath, List<FileRef> newFiles) {
        List<FileRef> files = newFiles.isEmpty() ? this.files : newFiles;
        CvCheck stored = cvCheck;
        return new Preparation(
                startedAt,
                newNotePath == null ? notePath : newNotePath,
                files,
                stored != null && isCvFile(stored.file(), files) ? stored : null);
    }

    private static boolean isCvFile(String path, List<FileRef> files) {
        return files.stream()
                .anyMatch(file -> file.kind() == FileRef.Kind.CV && file.path().equals(path));
    }
}
