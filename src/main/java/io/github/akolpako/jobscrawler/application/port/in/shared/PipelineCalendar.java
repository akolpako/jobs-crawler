package io.github.akolpako.jobscrawler.application.port.in.shared;

import java.time.LocalDate;
import java.time.ZoneId;

/**
 * The days of the pipeline: the request budget, the periods of the stats, the dates of briefs and applications.
 * They start at midnight in the zone of the schedule in the settings, {@code Europe/Zurich} before settings exist.
 */
public interface PipelineCalendar {

    ZoneId zone();

    LocalDate today();
}
