package io.github.akolpako.jobscrawler.domain.model;

/** The tokens one unit of a step takes in the estimate, and its web searches. */
public record StepTokens(long input, long output, int searches) {

    public StepTokens {
        if (input < 0 || output < 0 || searches < 0) {
            throw new IllegalArgumentException("negative tokens: " + input + ", " + output + ", " + searches);
        }
    }
}
