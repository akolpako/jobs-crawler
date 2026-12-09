package io.github.akolpako.jobscrawler.adapter.in.rest.pipeline;

import io.github.akolpako.jobscrawler.adapter.in.rest.config.source.SourceBadgeBody;
import org.jspecify.annotations.Nullable;

/** @param badge {@code null} when the source has no adapter */
record CollectingSourceBody(String source, @Nullable SourceBadgeBody badge) {}
