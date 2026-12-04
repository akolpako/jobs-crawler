package io.github.akolpako.jobscrawler.adapter.in.rest.tracker;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.application.port.in.tracker.TimelineEntry;
import io.github.akolpako.jobscrawler.domain.tracker.ApplicationStatus;
import java.time.LocalDate;
import org.jspecify.annotations.Nullable;

/**
 * @param at     {@code null} or absent for today
 * @param status one of the statuses an event sets; {@code null} or absent for a note alone
 * @param note   {@code null} or absent for none
 */
record EventRequest(
        @Nullable LocalDate at,

        @KeysOf(values = {"interview", "offer", "rejected", "withdrawn", "no_response"}) @Nullable
        String status,

        @Nullable String note) {

    TimelineEntry toEntry() {
        String key = status;
        return new TimelineEntry(at, key == null ? null : ApplicationStatus.ofEvent(key), note);
    }
}
