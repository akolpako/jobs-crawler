package io.github.akolpako.jobscrawler.application.fake;

import static org.mockito.BDDMockito.given;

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

    /** Makes a mocked calendar answer as this one, for a slice whose calendar is a shared mock. */
    public void stub(PipelineCalendar calendar) {
        given(calendar.zone()).willReturn(zone);
        given(calendar.today()).willReturn(today());
    }
}
