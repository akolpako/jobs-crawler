package io.github.akolpako.jobscrawler.adapter.in.mcp.tracker;

import io.github.akolpako.jobscrawler.adapter.in.mcp.vacancy.FileView;
import io.github.akolpako.jobscrawler.domain.tracker.Application;
import io.github.akolpako.jobscrawler.domain.tracker.ApplicationReminder;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.OptionalInt;
import org.jspecify.annotations.Nullable;

/**
 * An application without its version: the agent changes it from the user's words and the server tries again when
 * another write came first.
 *
 * @param events    what happened after sending, oldest first
 * @param reminder  {@code follow_up} or {@code no_answer} after a silence; {@code null} when nothing is due
 * @param quietDays days since the last event or since sending; {@code null} unless applied or interview
 */
record ApplicationView(
        String id,
        String company,
        @Nullable String companyId,
        String role,
        @Nullable String vacancyId,
        @Nullable String link,
        LocalDate appliedAt,
        String status,
        List<EventView> events,
        @Nullable String channel,
        @Nullable String salary,
        @Nullable String notePath,
        List<FileView> files,
        @Nullable String reminder,
        @Nullable Integer quietDays) {

    static ApplicationView from(Application application, LocalDate today) {
        OptionalInt quiet = application.quietDays(today);
        return new ApplicationView(
                Objects.requireNonNull(application.id(), "stored application has no id"),
                application.company(),
                application.companyId(),
                application.role(),
                application.vacancyId(),
                application.link(),
                application.appliedAt(),
                application.status().key(),
                application.events().stream().map(EventView::from).toList(),
                application.channel(),
                application.salary(),
                application.notePath(),
                application.files().stream().map(FileView::from).toList(),
                application.reminder(today).map(ApplicationReminder::key).orElse(null),
                quiet.isPresent() ? quiet.getAsInt() : null);
    }
}
