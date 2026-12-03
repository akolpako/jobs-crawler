package io.github.akolpako.jobscrawler.adapter.in.mcp.vacancy;

import org.jspecify.annotations.Nullable;

/**
 * @param rejectReason {@code null} unless rejected
 * @param rejectLabel  {@code null} unless rejected
 */
record StatusView(
        String id,
        String status,
        @Nullable String rejectReason,
        @Nullable String rejectLabel) {}
