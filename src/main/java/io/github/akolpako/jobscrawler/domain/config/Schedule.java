package io.github.akolpako.jobscrawler.domain.config;

import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import io.github.akolpako.jobscrawler.domain.shared.Texts;
import java.time.DateTimeException;
import java.time.ZoneId;

/**
 * When collections start on their own: on the {@code cron}, and on startup after a day without a successful
 * collection. The server checks the expression where it reads it; the domain only keeps it.
 *
 * @param enabled whether collections start on their own at all
 * @param cron    a Spring cron expression with six fields, seconds first, such as {@code 0 0 7 * * *}
 * @param zone    the time zone of {@code cron} and of the days of the pipeline (budget, stats, dates), such as
 *                {@code Europe/Zurich}
 */
public record Schedule(boolean enabled, String cron, String zone) {

    /** Fills settings stored before the schedule existed: every day at 07:00 in Zurich, switched off. */
    public static final Schedule DEFAULT = new Schedule(false, "0 0 7 * * *", "Europe/Zurich");

    public Schedule {
        Texts.requireNonBlank(cron, "cron");
        cron = cron.strip();
        Texts.requireNonBlank(zone, "zone");
        try {
            ZoneId.of(zone);
        } catch (DateTimeException e) {
            throw new InvalidValueException(ConfigRefusal.UNKNOWN_ZONE.with(zone), e);
        }
    }

    public ZoneId zoneId() {
        return ZoneId.of(zone);
    }
}
