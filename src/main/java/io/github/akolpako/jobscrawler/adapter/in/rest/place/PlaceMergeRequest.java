package io.github.akolpako.jobscrawler.adapter.in.rest.place;

import org.jspecify.annotations.Nullable;

/** @param placeId the other place, which is merged in and removed */
record PlaceMergeRequest(@Nullable String placeId) {}
