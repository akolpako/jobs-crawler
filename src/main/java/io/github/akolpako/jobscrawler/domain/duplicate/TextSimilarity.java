package io.github.akolpako.jobscrawler.domain.duplicate;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * How alike two posting texts are: the Jaccard coefficient of their sets of shingles, runs of {@value #SHINGLE}
 * words. Words are compared without case and accents, punctuation and layout do not count. A text shorter than a
 * shingle is one shingle of all its words. Texts in two languages share almost no shingles.
 */
public final class TextSimilarity {

    static final int SHINGLE = 5;

    private TextSimilarity() {}

    /** From 0 for texts without a shingle in common to 1 for texts with the same shingles. */
    public static double of(String first, String second) {
        Set<String> a = shingles(first);
        Set<String> b = shingles(second);
        if (a.isEmpty() || b.isEmpty()) {
            return 0;
        }
        Set<String> common = new HashSet<>(a);
        common.retainAll(b);
        return (double) common.size() / (a.size() + b.size() - common.size());
    }

    static Set<String> shingles(String text) {
        return shingles(words(text), SHINGLE);
    }

    /** Runs of {@code size} words; one run of all words when there are fewer. */
    static Set<String> shingles(List<String> words, int size) {
        if (words.isEmpty()) {
            return Set.of();
        }
        if (words.size() < size) {
            return Set.of(String.join(" ", words));
        }
        Set<String> shingles = new HashSet<>();
        for (int i = 0; i + size <= words.size(); i++) {
            shingles.add(String.join(" ", words.subList(i, i + size)));
        }
        return shingles;
    }

    /** The words of {@code text} in lower case, without accents ({@link TextWords}). */
    static List<String> words(String text) {
        return TextWords.keys(text);
    }
}
