package io.github.akolpako.jobscrawler.adapter.in.scheduler;

import io.github.akolpako.jobscrawler.application.port.in.collect.CollectUseCase;
import io.github.akolpako.jobscrawler.application.port.in.config.ConfigureUseCase;
import io.github.akolpako.jobscrawler.domain.config.Schedule;
import io.github.akolpako.jobscrawler.domain.config.Settings;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.support.CronExpression;
import org.springframework.stereotype.Component;

/**
 * Starts collections on the schedule of the settings. The schedule lives in the database and may change at
 * any time, so the server keeps no timer for it: once a minute it reads the settings and starts the collection the
 * cron fell due for in the last few minutes. Every instance does so; the use case lets one of them collect.
 *
 * <p>Off unless {@code jobs.schedule.enabled} is {@code true}, as in {@code docker-compose.yml}: tests and a server
 * started from the IDE must not send requests to job sites on their own.
 */
@Component
@EnableScheduling
@ConditionalOnBooleanProperty(CollectScheduler.PROPERTY)
class CollectScheduler {

    /** Switches the schedule and the startup collection on. */
    static final String PROPERTY = "jobs.schedule.enabled";

    /**
     * How long after it fell due a cron moment still starts a collection. Covers a minute the scheduler missed, for
     * example during a pause of the process; a schedule saved after its moment does not start that day's collection.
     */
    static final Duration WINDOW = Duration.ofMinutes(5);

    private static final Logger log = LoggerFactory.getLogger(CollectScheduler.class);

    private final ConfigureUseCase configure;
    private final CollectUseCase collect;
    private final Clock clock;

    CollectScheduler(ConfigureUseCase configure, CollectUseCase collect, Clock clock) {
        this.configure = configure;
        this.collect = collect;
        this.clock = clock;
    }

    /** At second 0 of every minute, so that runs a whole number of minutes apart start that far apart. */
    @Scheduled(cron = "0 * * * * *")
    void tick() {
        Optional<Settings> settings = configure.settings();
        if (settings.isEmpty()) {
            return;
        }
        Schedule schedule = settings.get().schedule();
        if (!schedule.enabled()) {
            return;
        }
        Instant due;
        try {
            due = due(schedule, clock.instant());
        } catch (IllegalArgumentException e) {
            log.warn(
                    "No scheduled collection: settings.schedule.cron '{}' is invalid: {}",
                    schedule.cron(),
                    e.getMessage());
            return;
        }
        if (due == null) {
            return;
        }
        Optional<List<String>> started = collect.startScheduled(due);
        started.ifPresent(runIds -> log.info("Scheduled collection for {} started: runs {}", due, runIds));
    }

    /**
     * The latest moment of the schedule's cron in {@link #WINDOW} before {@code now}, {@code now} included.
     *
     * @return {@code null} when the cron has no moment in the window
     * @throws IllegalArgumentException when the cron is not a valid expression
     */
    static @Nullable Instant due(Schedule schedule, Instant now) {
        CronExpression cron = CronExpression.parse(schedule.cron());
        ZonedDateTime until = now.atZone(schedule.zoneId());
        ZonedDateTime from = until.minus(WINDOW);
        Instant due = null;
        for (ZonedDateTime next = cron.next(from); next != null && !next.isAfter(until); next = cron.next(next)) {
            due = next.toInstant();
        }
        return due;
    }
}
