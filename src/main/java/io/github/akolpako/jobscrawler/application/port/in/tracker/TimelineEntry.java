package io.github.akolpako.jobscrawler.application.port.in.tracker;

import io.github.akolpako.jobscrawler.domain.tracker.ApplicationStatus;
import java.time.LocalDate;
import org.jspecify.annotations.Nullable;

/**
 * An event to record on the timeline of an application: a change of status, with or without a note, or a note alone.
 *
 * @param at     {@code null} for today
 * @param status {@code null} for a note alone
 * @param note   {@code null} or blank for none
 */
public record TimelineEntry(
        @Nullable LocalDate at,
        @Nullable ApplicationStatus status,
        @Nullable String note) {}
