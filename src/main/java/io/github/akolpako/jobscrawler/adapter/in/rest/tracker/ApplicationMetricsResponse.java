package io.github.akolpako.jobscrawler.adapter.in.rest.tracker;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.domain.tracker.ApplicationStatus;
import java.util.Map;

/**
 * Numbers of all the applications for the metrics of the screen.
 *
 * @param statuses applications in each status, by its key, every status listed
 */
record ApplicationMetricsResponse(
        int sentThisMonth, @KeysOf(ApplicationStatus.class) Map<String, Long> statuses) {}
