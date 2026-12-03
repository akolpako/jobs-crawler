package io.github.akolpako.jobscrawler.application.collect;

import io.github.akolpako.jobscrawler.application.company.CompanyRegistry;
import io.github.akolpako.jobscrawler.application.duplicate.DuplicateChecks;
import io.github.akolpako.jobscrawler.application.place.PlaceLocator;

/** Where a stored card finds its company, the places of its city and the earlier postings it may repeat. */
public record Registries(CompanyRegistry companies, PlaceLocator places, DuplicateChecks duplicates) {}
