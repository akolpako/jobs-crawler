package io.github.akolpako.jobscrawler.domain.evaluation;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

/**
 * A band of the score: the review lists rated vacancies by band. The bounds are the same for every user and are not
 * configured.
 */
public enum Band {
    /** Score 80 to 100. */
    GREEN("Green", 80, Score.MAX),
    /** Score 50 to 79. */
    YELLOW("Yellow", 50, 79),
    /** Score 0 to 49. */
    RED("Red", Score.MIN, 49);

    private final String label;
    private final int from;
    private final int to;

    Band(String label, int from, int to) {
        this.label = label;
        this.from = from;
        this.to = to;
    }

    /** The band of a score from 0 to 100. */
    public static Band of(int score) {
        for (Band band : values()) {
            if (score >= band.from && score <= band.to) {
                return band;
            }
        }
        throw new IllegalArgumentException("A score is from " + Score.MIN + " to " + Score.MAX + ", not " + score);
    }

    /** The band with this key; empty for any other key, {@code watch} included. */
    public static Optional<Band> byKey(String key) {
        return Arrays.stream(values()).filter(band -> band.key().equals(key)).findFirst();
    }

    /** The key stored as the rating's group, for example {@code green}. */
    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }

    public String label() {
        return label;
    }

    /** The lowest score of the band. */
    public int from() {
        return from;
    }

    /** The highest score of the band. */
    public int to() {
        return to;
    }

    /** The band in words: "Score 80 to 100". */
    public String describe() {
        return "Score " + from + " to " + to;
    }
}
