package io.github.akolpako.jobscrawler.domain.cv;

/** Where the words of a vacancy come from. */
public enum KeywordSource {
    /** Technical names told by their shape, without a model. */
    SHAPE,
    /** The words a model picked from the vacancy. */
    MODEL
}
