package io.github.akolpako.jobscrawler.application.port.in.pipeline;

import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.time.LocalDate;

/** Numbers of a period. */
public interface StatsUseCase {

    /**
     * @param from first day, included
     * @param to   last day, included
     * @throws InvalidValueException when {@code from} is after {@code to}
     */
    Stats stats(LocalDate from, LocalDate to);
}
