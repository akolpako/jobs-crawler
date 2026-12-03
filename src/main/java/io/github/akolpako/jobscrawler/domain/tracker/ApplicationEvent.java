package io.github.akolpako.jobscrawler.domain.tracker;

import io.github.akolpako.jobscrawler.domain.shared.Texts;
import java.time.LocalDate;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/** What happened to an application after it was sent, on the day it happened. */
public sealed interface ApplicationEvent {

    LocalDate at();

    /**
     * The application reached {@code status}, or reached it once more: a second interview, a second silence.
     *
     * @param note the reason of a rejection, the stage, who took part; {@code null} when the user said nothing
     */
    record StatusChange(
            LocalDate at,
            ApplicationStatus status,
            @Nullable String note) implements ApplicationEvent {

        public StatusChange {
            Objects.requireNonNull(at, "at");
            Objects.requireNonNull(status, "status");
            if (status == ApplicationStatus.APPLIED) {
                throw new IllegalArgumentException("applied is where an application starts, not an event");
            }
        }
    }

    /** Something that happened without changing the status: a test task received, an interview scheduled. */
    record Note(LocalDate at, String text) implements ApplicationEvent {

        public Note {
            Objects.requireNonNull(at, "at");
            Texts.requireNonBlank(text, "text");
        }
    }
}
