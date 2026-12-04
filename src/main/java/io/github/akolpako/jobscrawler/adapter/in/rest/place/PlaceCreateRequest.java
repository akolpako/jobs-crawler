package io.github.akolpako.jobscrawler.adapter.in.rest.place;

import java.util.List;
import org.jspecify.annotations.Nullable;

/** @param path the steps to the place from its country or from a known place down, required */
record PlaceCreateRequest(@Nullable List<StepRequest> path) {}
