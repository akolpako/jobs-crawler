package io.github.akolpako.jobscrawler.application.shared;

import io.github.akolpako.jobscrawler.application.port.in.shared.PipelineCalendar;
import io.github.akolpako.jobscrawler.application.port.out.config.SettingsRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;

/**
 * The time of the pipeline. The zone is read from the settings on every call, so a change in the UI applies at once
 * on every instance; a caller that needs it for many values reads it once.
 */
public final class PipelineClock implements PipelineCalendar {

    private final SettingsRepository settings;
    private final Clock clock;

    public PipelineClock(SettingsRepository settings, Clock clock) {
        this.settings = settings;
        this.clock = clock;
    }

    public Instant now() {
        return clock.instant();
    }

    @Override
    public ZoneId zone() {
        return settings.find().map(stored -> stored.schedule().zoneId()).orElse(ZoneOffset.UTC);
    }

    @Override
    public LocalDate today() {
        return LocalDate.ofInstant(clock.instant(), zone());
    }
}
