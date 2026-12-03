package io.github.akolpako.jobscrawler.adapter.in.rest.company;

import org.jspecify.annotations.Nullable;

/** @param reviews {@code null} when the search did not show the number */
record EmployerRatingBody(double value, @Nullable Integer reviews, String source) {}
