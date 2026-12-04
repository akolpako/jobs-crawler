package io.github.akolpako.jobscrawler.adapter.in.rest.tracker;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.domain.tracker.ApplicationEvent;
import io.github.akolpako.jobscrawler.domain.tracker.ApplicationStatus;
import java.time.LocalDate;
import org.jspecify.annotations.Nullable;

/**
 * @param status {@code null} for a note that does not change the status
 * @param note   {@code null} for a change of status the user said nothing about
 */
record EventBody(
        LocalDate at,
        @KeysOf(ApplicationStatus.class) @Nullable String status,
        @Nullable String note) {

    static EventBody from(ApplicationEvent event) {
        return switch (event) {
            case ApplicationEvent.StatusChange change ->
                new EventBody(change.at(), change.status().key(), change.note());
            case ApplicationEvent.Note note -> new EventBody(note.at(), null, note.text());
        };
    }
}
