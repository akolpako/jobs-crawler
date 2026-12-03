package io.github.akolpako.jobscrawler.adapter.in.mcp.duplicate;

import java.util.List;

/**
 * One page of the pairs of the journal.
 *
 * @param page  zero-based
 * @param total pairs on all pages
 */
record DuplicatePageView(List<DuplicatePairView> pairs, int page, int size, long total) {}
