package io.github.akolpako.jobscrawler.adapter.in.mcp.vacancy;

import java.util.List;

/**
 * @param placesWaiting spellings of places waiting for the filter agent, which step 2a marks besides vacancies
 * @param language      the user's main language, the one translations go into
 */
record SearchView(List<SummaryView> items, int page, int size, long total, long placesWaiting, String language) {}
