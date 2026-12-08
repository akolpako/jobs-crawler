package io.github.akolpako.jobscrawler.adapter.in.startup;

import java.nio.file.Path;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Bound from {@code jobs.preset}, which the environment variable {@code JOBS_PRESET} sets.
 *
 * @param preset directory of the preset to load into an empty database; {@code null} when none is configured, empty
 *     when {@code JOBS_PRESET} is set to an empty value
 */
@ConfigurationProperties("jobs")
public record PresetProperties(@Nullable Path preset) {}
