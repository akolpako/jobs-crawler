package io.github.akolpako.jobscrawler.application.fake;

import io.github.akolpako.jobscrawler.application.port.in.shared.PipelineCalendar;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

/** The days of the pipeline at one moment in one zone, for the tests of the adapters that read them. */
public record FixedCalendar(Instant now, ZoneId zone) implements PipelineCalendar {

    public static final ZoneId ZURICH = ZoneId.of("Europe/Zurich");

    @Override
    public LocalDate today() {
        return LocalDate.ofInstant(now, zone);
    }
}
