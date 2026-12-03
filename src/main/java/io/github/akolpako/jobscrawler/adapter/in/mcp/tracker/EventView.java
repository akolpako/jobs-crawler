package io.github.akolpako.jobscrawler.adapter.in.mcp.tracker;

import io.github.akolpako.jobscrawler.domain.tracker.ApplicationEvent;
import java.time.LocalDate;
import org.jspecify.annotations.Nullable;

/**
 * @param status {@code null} for a note that does not change the status
 * @param note   {@code null} for a change of status the user said nothing about
 */
record EventView(
        LocalDate at, @Nullable String status, @Nullable String note) {

    static EventView from(ApplicationEvent event) {
        return switch (event) {
            case ApplicationEvent.StatusChange change ->
                new EventView(change.at(), change.status().key(), change.note());
            case ApplicationEvent.Note note -> new EventView(note.at(), null, note.text());
        };
    }
}
