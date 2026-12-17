package io.github.akolpako.jobscrawler.domain.run;

/** How the card check of a collect run ended. The texts of the run are downloaded after every one of them. */
public enum CardCheckOutcome {
    /** Every card to judge was sent. */
    DONE,
    /** The limit of cards of one run left some unjudged. */
    LIMIT_CARDS,
    /** The limit of cost of one run left some unjudged. */
    LIMIT_COST,
    /** The limit of time of one run left some unjudged. */
    LIMIT_TIME,
    /** No key of a provider is stored. */
    NO_KEY,
    /** The provider offers no model for the choice of the AI settings. */
    MODEL_UNAVAILABLE,
    /** The server knows no price of the model, so the limit of cost could not hold; nothing was sent. */
    PRICE_UNKNOWN,
    PROVIDER_ERROR,
    /** The answer was not in the shape asked for, after the correction too. */
    MALFORMED_REPLY
}
