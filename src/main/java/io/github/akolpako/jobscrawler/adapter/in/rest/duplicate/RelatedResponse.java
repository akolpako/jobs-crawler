package io.github.akolpako.jobscrawler.adapter.in.rest.duplicate;

import java.util.List;

/**
 * The group of similar vacancies of one vacancy.
 *
 * @param id      the vacancy asked about
 * @param members every vacancy of the group, the one asked about included, earliest found first
 */
record RelatedResponse(String id, List<RelatedBody> members) {}
