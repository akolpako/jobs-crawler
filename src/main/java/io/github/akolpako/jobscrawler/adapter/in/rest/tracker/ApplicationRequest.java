package io.github.akolpako.jobscrawler.adapter.in.rest.tracker;

import java.time.LocalDate;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * @param link      {@code null} when the posting's address is not known
 * @param appliedAt {@code null} or absent for today
 * @param channel   how it was sent; {@code null} or blank when not told
 * @param salary    the salary asked for; {@code null} or blank when not told
 * @param notePath  full path of the user's note; {@code null} when none is known
 * @param files     the files sent; {@code null} or empty when none are known
 */
record ApplicationRequest(
        @Nullable String company,
        @Nullable String role,
        @Nullable String link,
        @Nullable LocalDate appliedAt,
        @Nullable String channel,
        @Nullable String salary,
        @Nullable String notePath,
        @Nullable List<@Nullable FileRequest> files) {}
