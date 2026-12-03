package io.github.akolpako.jobscrawler.application.collect;

import io.github.akolpako.jobscrawler.application.port.out.collect.VacancySource;
import io.github.akolpako.jobscrawler.domain.config.SourceConfig;

/** A source a collection searches: its stored config and the adapter that talks to the site. */
record SelectedSource(SourceConfig config, VacancySource adapter) {}
