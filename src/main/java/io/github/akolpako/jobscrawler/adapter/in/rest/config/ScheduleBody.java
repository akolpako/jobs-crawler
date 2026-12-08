package io.github.akolpako.jobscrawler.adapter.in.rest.config;

import io.github.akolpako.jobscrawler.domain.config.Schedule;

/**
 * When collections start on their own.
 *
 * @param cron a Spring cron expression, six fields with seconds first, such as {@code 0 0 7 * * *}
 * @param zone the time zone of {@code cron} and of the days of the pipeline, such as {@code Europe/Zurich}
 */
public record ScheduleBody(boolean enabled, String cron, String zone) {

    static ScheduleBody from(Schedule schedule) {
        return new ScheduleBody(schedule.enabled(), schedule.cron(), schedule.zone());
    }
}
