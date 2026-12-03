package io.github.akolpako.jobscrawler.adapter.in.rest.config;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.Requests;
import io.github.akolpako.jobscrawler.domain.config.Schedule;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import org.jspecify.annotations.Nullable;
import org.springframework.scheduling.support.CronExpression;

/**
 * When collections start on their own.
 *
 * @param cron a Spring cron expression, six fields with seconds first, such as {@code 0 0 7 * * *}
 * @param zone the time zone of {@code cron} and of the days of the pipeline, such as {@code Europe/Zurich}
 */
record ScheduleBody(
        @Nullable Boolean enabled,
        @Nullable String cron,
        @Nullable String zone) {

    static ScheduleBody from(Schedule schedule) {
        return new ScheduleBody(schedule.enabled(), schedule.cron(), schedule.zone());
    }

    Schedule toDomain() {
        boolean on = Requests.required(enabled, "schedule.enabled");
        String expression = Requests.required(cron, "schedule.cron");
        if (!CronExpression.isValidExpression(expression.strip())) {
            throw new InvalidValueException("schedule.cron '" + expression
                    + "' is not a cron expression of six fields, seconds first, such as '0 0 7 * * *'");
        }
        return new Schedule(on, expression, Requests.required(zone, "schedule.zone"));
    }
}
