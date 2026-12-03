package io.github.akolpako.jobscrawler.adapter.in.rest.tracker;

import java.util.Map;

/**
 * Numbers of all the applications for the metrics of the screen.
 *
 * @param statuses applications in each status, by its key, every status listed
 */
record ApplicationMetricsResponse(int sentThisMonth, Map<String, Long> statuses) {}
