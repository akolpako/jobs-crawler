package io.github.akolpako.jobscrawler.domain.model;

/** What one call to a provider used: tokens of each kind and web searches. */
public record TokenUsage(long input, long output, long cacheWrite, long cacheRead, int webSearches) {

    public static final TokenUsage NONE = new TokenUsage(0, 0, 0, 0, 0);

    public TokenUsage {
        if (input < 0 || output < 0 || cacheWrite < 0 || cacheRead < 0 || webSearches < 0) {
            throw new IllegalArgumentException("negative usage");
        }
    }

    public TokenUsage plus(TokenUsage other) {
        return new TokenUsage(
                input + other.input,
                output + other.output,
                cacheWrite + other.cacheWrite,
                cacheRead + other.cacheRead,
                webSearches + other.webSearches);
    }
}
