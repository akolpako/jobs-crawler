package io.github.akolpako.jobscrawler.domain.vacancy;

import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * What the skill reports on a preparation in one call.
 *
 * @param notePath {@code null} keeps the stored one
 * @param files    empty keeps the stored ones
 * @param cvCheck  {@code null} keeps the stored check while its file stays a {@code cv} file
 */
public record PreparationChange(@Nullable String notePath, List<FileRef> files, CvCheck.@Nullable Result cvCheck) {

    public PreparationChange {
        files = List.copyOf(files);
    }

    /** Only the paths, no check. */
    public static PreparationChange paths(@Nullable String notePath, List<FileRef> files) {
        return new PreparationChange(notePath, files, null);
    }
}
