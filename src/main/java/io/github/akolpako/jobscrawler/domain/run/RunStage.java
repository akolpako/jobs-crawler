package io.github.akolpako.jobscrawler.domain.run;

/** Pipeline stage a {@link Run} belongs to. */
public enum RunStage {
    COLLECT,
    FILTER,
    RATING,
    /** A run of the built-in evaluation: the server evaluates with a model of a provider. */
    EVALUATE,
    /** A call of the model for recommendations on the CV; its source is the target, {@code general} or a vacancy. */
    CV
}
