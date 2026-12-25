package io.github.akolpako.jobscrawler.application.port.in.model;

/** What a cost of a task is counted for. */
public enum CostUnit {
    /** The first run over as many vacancies as {@link ModelOptions#typicalVacancies}. */
    TYPICAL_RUN,
    /** One call the user starts by hand. */
    CALL,
    /** One collection of one source. */
    SOURCE_RUN
}
