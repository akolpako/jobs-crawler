package io.github.akolpako.jobscrawler.application.port.in.tracker;

import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import io.github.akolpako.jobscrawler.domain.tracker.TrackerRefusal;
import io.github.akolpako.jobscrawler.domain.vacancy.FileRef;
import java.time.LocalDate;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * A change of a stored application. The paths follow the rules of a preparation and, for an application of the
 * pipeline, move the preparation of its vacancy too.
 *
 * @param event     {@code null} records none
 * @param appliedAt {@code null} keeps the stored day
 * @param channel   {@code null} keeps the stored channel; blank erases it
 * @param salary    {@code null} keeps the stored salary; blank erases it
 * @param notePath  {@code null} keeps the stored note path
 * @param files     empty keeps the stored files
 */
public record ApplicationUpdate(
        @Nullable TimelineEntry event,
        @Nullable LocalDate appliedAt,
        @Nullable String channel,
        @Nullable String salary,
        @Nullable String notePath,
        List<FileRef> files) {

    public ApplicationUpdate {
        files = List.copyOf(files);
        if (event == null
                && appliedAt == null
                && channel == null
                && salary == null
                && notePath == null
                && files.isEmpty()) {
            throw new InvalidValueException(TrackerRefusal.NOTHING_TO_CHANGE.with());
        }
    }

    /** Whether the note path or the files change. */
    public boolean movesPaths() {
        return notePath != null || !files.isEmpty();
    }
}
