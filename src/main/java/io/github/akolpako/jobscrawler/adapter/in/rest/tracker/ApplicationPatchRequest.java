package io.github.akolpako.jobscrawler.adapter.in.rest.tracker;

import io.github.akolpako.jobscrawler.application.port.in.tracker.ApplicationUpdate;
import io.github.akolpako.jobscrawler.application.port.in.tracker.TimelineEntry;
import java.time.LocalDate;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * A change of an application. An absent or {@code null} field keeps the stored value.
 *
 * @param version the version the client read; required
 * @param channel an empty string erases the stored channel
 * @param salary  an empty string erases the stored salary
 * @param files   replace the stored files whole; empty keeps them
 */
record ApplicationPatchRequest(
        @Nullable Long version,
        @Nullable EventRequest event,
        @Nullable LocalDate appliedAt,
        @Nullable String channel,
        @Nullable String salary,
        @Nullable String notePath,
        @Nullable List<@Nullable FileRequest> files) {

    ApplicationUpdate toUpdate() {
        EventRequest given = event;
        TimelineEntry entry = given == null ? null : given.toEntry();
        return new ApplicationUpdate(entry, appliedAt, channel, salary, notePath, FileRequest.toDomain(files));
    }
}
