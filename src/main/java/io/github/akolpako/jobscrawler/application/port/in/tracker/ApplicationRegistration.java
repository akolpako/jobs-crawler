package io.github.akolpako.jobscrawler.application.port.in.tracker;

import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import io.github.akolpako.jobscrawler.domain.tracker.TrackerRefusal;
import io.github.akolpako.jobscrawler.domain.vacancy.FileRef;
import java.time.LocalDate;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * An application sent outside the pipeline.
 *
 * @param link      {@code null} when the posting's address is not known
 * @param appliedAt {@code null} for today
 * @param channel   {@code null} or blank when not told
 * @param salary    {@code null} or blank when not told
 * @param notePath  {@code null} when the skill did not name one
 * @param files     the files sent; empty when none are named
 */
public record ApplicationRegistration(
        String company,
        String role,
        @Nullable String link,
        @Nullable LocalDate appliedAt,
        @Nullable String channel,
        @Nullable String salary,
        @Nullable String notePath,
        List<FileRef> files) {

    public ApplicationRegistration {
        if (company == null || company.isBlank() || role == null || role.isBlank()) {
            throw new InvalidValueException(TrackerRefusal.COMPANY_ROLE_BLANK.with());
        }
        files = List.copyOf(files);
    }
}
