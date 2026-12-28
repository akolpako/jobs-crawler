package io.github.akolpako.jobscrawler.application.port.out.model;

/** Why a provider gave no answer; a run of the evaluation ends with the matching reason. */
public enum ProviderFailure {
    /** The key is wrong, revoked or lacks the permission. */
    KEY_REJECTED,
    /** The account cannot pay. */
    BILLING,
    /** The model is not available to the key. */
    MODEL_UNAVAILABLE,
    /** The key gives no web search, which the request needs. */
    WEB_SEARCH_UNAVAILABLE,
    /** The provider refused the request as it is; its message says why. */
    REJECTED_REQUEST,
    /** The request is too large for the provider. */
    TOO_LARGE,
    /** Too many requests, still after waiting. */
    RATE_LIMITED,
    /** The provider is overloaded, failing or out of reach, still after waiting. */
    UNAVAILABLE,
    /** The caller gave the call up while the client waited to send it again. */
    CANCELLED
}
