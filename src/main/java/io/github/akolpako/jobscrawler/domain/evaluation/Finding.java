package io.github.akolpako.jobscrawler.domain.evaluation;

import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * What a vacancy text shows for one plus or minus the rating marks, in the rater's words: the UI names the rule by
 * it. {@link Criteria#rate} bounds new ones to {@value #MAX_WORDS} words and {@value #MAX_LENGTH} characters; a stored
 * one is read as it is.
 *
 * @param n     the number of the plus or minus
 * @param words a short phrase, such as {@code Senior with ownership}
 */
public record Finding(int n, String words) {

    /** The most words of a new finding, separated by whitespace. */
    public static final int MAX_WORDS = 3;

    /** The most characters of a new finding: it is shown as a chip. */
    public static final int MAX_LENGTH = 30;

    private static final Pattern SPACE = Pattern.compile("\\s+");

    public Finding {
        Objects.requireNonNull(words, "words");
        words = words.strip();
        if (words.isEmpty()) {
            throw new InvalidValueException(EvaluationRefusal.FOUND_BLANK.with(n));
        }
    }

    /**
     * Refuses {@code words} of a new finding past {@value #MAX_WORDS} words or {@value #MAX_LENGTH} characters.
     *
     * @throws InvalidValueException when they do not fit
     */
    static void requireFits(String words) {
        if (!fits(words)) {
            throw new InvalidValueException(EvaluationRefusal.FOUND_TOO_LONG.with(
                    words, wordCount(words), words.length(), MAX_WORDS, MAX_LENGTH));
        }
    }

    /** The whitespace-separated tokens: {@code Java, Spring, Kafka} has 3, a hyphenated compound counts as 1. */
    private static int wordCount(String words) {
        return SPACE.split(words).length;
    }

    private static boolean fits(String words) {
        return wordCount(words) <= MAX_WORDS && words.length() <= MAX_LENGTH;
    }
}
