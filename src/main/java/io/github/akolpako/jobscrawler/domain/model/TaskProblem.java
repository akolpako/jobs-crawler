package io.github.akolpako.jobscrawler.domain.model;

/** Why a task has no model it can work with. */
public enum TaskProblem {
    /** The user has not chosen a model yet. */
    NO_CHOICE,

    /** The key may use none of the models of the choice. */
    MODEL_UNAVAILABLE,
    /** The task needs a web search, which the provider or the model does not have. */
    NO_WEB_SEARCH,
    /** The run has a limit by money and the server knows no price of the model, so the limit could not hold. */
    PRICE_UNKNOWN
}
