package io.github.akolpako.jobscrawler.adapter.in.scheduler;

/**
 * Whether this server starts collections on its own, what the settings cannot say: {@code settings.schedule.enabled}
 * starts nothing on a server that runs without the schedule.
 */
@FunctionalInterface
public interface ServerSchedule {

    boolean runs();
}
