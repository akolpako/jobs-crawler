package io.github.akolpako.jobscrawler.adapter.in.rest.vacancy;

import org.jspecify.annotations.Nullable;

/** @param into the vacancy to keep; {@code null} for the one the vacancy is linked to */
record VacancyMergeRequest(@Nullable String into) {}
