package io.github.akolpako.jobscrawler.adapter.in.rest.tracker;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.adapter.in.rest.vacancy.FileBody;
import io.github.akolpako.jobscrawler.domain.tracker.Application;
import io.github.akolpako.jobscrawler.domain.tracker.ApplicationReminder;
import io.github.akolpako.jobscrawler.domain.tracker.ApplicationStatus;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.OptionalInt;
import org.jspecify.annotations.Nullable;

/**
 * @param companyId {@code null} when the company is not stored
 * @param vacancyId {@code null} for an application outside the pipeline
 * @param link      {@code null} when the posting's address is not known
 * @param events    what happened after sending, oldest first
 * @param channel   {@code null} when not told
 * @param salary    {@code null} when not told
 * @param notePath  full path of the user's note; {@code null} when none is known
 * @param version   the version a change sends back
 * @param nextStatuses the statuses an event may set now; empty for a final status, when only a note is left
 * @param reminder  {@code follow_up} or {@code no_answer} after a silence; {@code null} when nothing is due
 * @param quietDays days since the last event or since sending; {@code null} unless applied or interview
 */
record ApplicationResponse(
        String id,
        String company,
        @Nullable String companyId,
        String role,
        @Nullable String vacancyId,
        @Nullable String link,
        LocalDate appliedAt,
        @KeysOf(ApplicationStatus.class) String status,
        List<EventBody> events,
        @Nullable String channel,
        @Nullable String salary,
        @Nullable String notePath,
        List<FileBody> files,
        long version,

        @KeysOf(values = {"interview", "offer", "rejected", "withdrawn", "no_response"})
        List<String> nextStatuses,

        @KeysOf(ApplicationReminder.class) @Nullable String reminder,
        @Nullable Integer quietDays) {

    static ApplicationResponse from(Application application, LocalDate today) {
        OptionalInt quiet = application.quietDays(today);
        return new ApplicationResponse(
                Objects.requireNonNull(application.id(), "stored application has no id"),
                application.company(),
                application.companyId(),
                application.role(),
                application.vacancyId(),
                application.link(),
                application.appliedAt(),
                application.status().key(),
                application.events().stream().map(EventBody::from).toList(),
                application.channel(),
                application.salary(),
                application.notePath(),
                application.files().stream().map(FileBody::from).toList(),
                Objects.requireNonNull(application.version(), "stored application has no version"),
                application.nextStatuses().stream().map(ApplicationStatus::key).toList(),
                application.reminder(today).map(ApplicationReminder::key).orElse(null),
                quiet.isPresent() ? quiet.getAsInt() : null);
    }
}
