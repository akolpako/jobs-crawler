package io.github.akolpako.jobscrawler.domain.evaluation;

/**
 * The score of a rated vacancy: {@code raw} is the sum of the weights of its pluses and
 * minuses, {@code value} the raw score on a scale of 0 to 100,
 * {@code round(100 * (raw - min) / (max - min))}, where {@code max} is the sum of the positive weights of the
 * criteria and {@code min} the sum of the negative ones.
 *
 * @param raw   the sum of the weights
 * @param value from {@value #MIN} to {@value #MAX}
 */
public record Score(int raw, int value) {

    public static final int MIN = 0;
    public static final int MAX = 100;

    public Score {
        if (value < MIN || value > MAX) {
            throw new IllegalArgumentException("A score is from " + MIN + " to " + MAX + ", not " + value);
        }
    }

    /**
     * Scales a raw score.
     *
     * @param min the sum of the negative weights
     * @param max the sum of the positive weights, above {@code min}
     */
    public static Score of(int raw, int min, int max) {
        if (max <= min) {
            throw new IllegalArgumentException("The highest raw score " + max + " must be above the lowest " + min);
        }
        int clamped = Math.clamp(raw, min, max);
        return new Score(raw, (int) Math.round(100.0 * (clamped - min) / (max - min)));
    }

    public Band band() {
        return Band.of(value);
    }
}
