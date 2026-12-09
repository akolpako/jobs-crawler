package io.github.akolpako.jobscrawler.adapter.out.mongo;

import io.github.akolpako.jobscrawler.domain.tracker.Application;
import io.github.akolpako.jobscrawler.domain.tracker.ApplicationEvent;
import io.github.akolpako.jobscrawler.domain.tracker.ApplicationEvent.Note;
import io.github.akolpako.jobscrawler.domain.tracker.ApplicationEvent.StatusChange;
import io.github.akolpako.jobscrawler.domain.tracker.ApplicationStatus;
import java.time.LocalDate;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * {@code appliedAt} and the days of events are ISO date strings, as are the other days in the database. Older
 * documents lack {@code channel}, {@code salary}, {@code status}, {@code events} and {@code files}: they read as an
 * application still {@code applied}, with nothing more told.
 *
 * @param status           a copy of {@link Application#status()}, so the collection can be filtered and exported
 *                         without the domain; never read back, the status follows from the events
 * @param events           absent in older documents, read as empty
 * @param registrationKeys {@link Application#registrationKeys()}; absent for an application of the pipeline, so its
 *                         unique index leaves it out
 * @param version          {@code null} before the first write
 */
@Document(ApplicationDocument.COLLECTION)
public record ApplicationDocument(
        @Id String id,
        String company,
        @Nullable String companyId,
        String role,
        @Nullable String vacancyId,
        @Nullable String link,
        String appliedAt,
        @Nullable String channel,
        @Nullable String salary,
        @Nullable String notePath,
        @Nullable List<VacancyDocument.FileDocument> files,
        @Nullable String status,
        @Nullable List<EventDocument> events,
        @Nullable List<String> registrationKeys,
        @Version @Nullable Long version) {

    public static final String COLLECTION = "applications";
    public static final String REGISTRATION_KEYS = "registrationKeys";

    public static ApplicationDocument from(Application application, String id) {
        List<String> keys = application.registrationKeys();
        return new ApplicationDocument(
                id,
                application.company(),
                application.companyId(),
                application.role(),
                application.vacancyId(),
                application.link(),
                application.appliedAt().toString(),
                application.channel(),
                application.salary(),
                application.notePath(),
                application.files().stream()
                        .map(VacancyDocument.FileDocument::from)
                        .toList(),
                Keys.of(application.status()),
                application.events().stream().map(EventDocument::from).toList(),
                keys.isEmpty() ? null : keys,
                application.version());
    }

    public Application toDomain() {
        List<VacancyDocument.FileDocument> storedFiles = files;
        List<EventDocument> storedEvents = events;
        return new Application(
                id,
                company,
                companyId,
                role,
                vacancyId,
                link,
                LocalDate.parse(appliedAt),
                channel,
                salary,
                notePath,
                storedFiles == null
                        ? List.of()
                        : storedFiles.stream()
                                .map(VacancyDocument.FileDocument::toDomain)
                                .toList(),
                storedEvents == null
                        ? List.of()
                        : storedEvents.stream().map(event -> event.toDomain(id)).toList(),
                version);
    }

    /**
     * An event as a flat document: with {@code status} a change of status, without it a note.
     *
     * @param status {@code null} for a note
     * @param note   {@code null} for a change of status the user said nothing about
     */
    record EventDocument(
            String at, @Nullable String status, @Nullable String note) {

        static EventDocument from(ApplicationEvent event) {
            return switch (event) {
                case StatusChange change ->
                    new EventDocument(change.at().toString(), Keys.of(change.status()), change.note());
                case Note note -> new EventDocument(note.at().toString(), null, note.text());
            };
        }

        /** @throws IllegalStateException when the event has neither status nor note, or a status no event sets */
        ApplicationEvent toDomain(String applicationId) {
            LocalDate day = LocalDate.parse(at);
            String key = status;
            String text = note;
            if (key == null) {
                if (text == null || text.isBlank()) {
                    throw new IllegalStateException(
                            "An event of application " + applicationId + " on " + at + " has neither status nor note");
                }
                return new Note(day, text);
            }
            return new StatusChange(day, eventStatus(key, applicationId), text);
        }

        private ApplicationStatus eventStatus(String key, String applicationId) {
            ApplicationStatus parsed;
            try {
                parsed = Keys.parse(ApplicationStatus.class, key);
            } catch (IllegalArgumentException e) {
                throw new IllegalStateException(
                        "An event of application " + applicationId + " on " + at + " has an unknown status " + key, e);
            }
            if (parsed == ApplicationStatus.APPLIED) {
                throw new IllegalStateException("An event of application " + applicationId + " on " + at
                        + " sets applied, where an application starts");
            }
            return parsed;
        }
    }
}
