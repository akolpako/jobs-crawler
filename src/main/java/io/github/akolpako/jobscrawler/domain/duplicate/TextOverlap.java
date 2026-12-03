package io.github.akolpako.jobscrawler.domain.duplicate;

import java.util.HashSet;
import java.util.Set;

/**
 * How much of two texts is the same, over shingles of {@value #SHINGLE} words. Containment does not punish a longer
 * text for what it adds, a header and an address on one site, criteria on another, so one vacancy on two sites stays
 * close to 1 where Jaccard gives about 0.8. The ratio of lengths guards against a short text that a long page holds
 * whole.
 *
 * @param containment the shingles in common over those of the shorter text, from 0 to 1
 * @param lengthRatio the shingles of the shorter text over those of the longer, from 0 to 1
 * @param jaccard     the shingles in common over those of either, from 0 to 1; shown, it decides nothing
 * @param words       the compared words of the first text
 * @param otherWords  the compared words of the second text
 */
public record TextOverlap(double containment, double lengthRatio, double jaccard, int words, int otherWords) {

    static final int SHINGLE = 3;

    /** A text with fewer words gives no signal: two short templates are alike whatever the vacancy. */
    public static final int MIN_WORDS = 100;

    public TextOverlap {
        requireShare(containment, "containment");
        requireShare(lengthRatio, "lengthRatio");
        requireShare(jaccard, "jaccard");
        if (words < 0 || otherWords < 0) {
            throw new IllegalArgumentException("word counts must not be negative");
        }
    }

    public static TextOverlap of(ComparedText one, ComparedText other) {
        Set<String> a = TextSimilarity.shingles(one.keys(), SHINGLE);
        Set<String> b = TextSimilarity.shingles(other.keys(), SHINGLE);
        int ourWords = one.words().size();
        int theirWords = other.words().size();
        if (a.isEmpty() || b.isEmpty()) {
            return new TextOverlap(0, 0, 0, ourWords, theirWords);
        }
        Set<String> common = new HashSet<>(a);
        common.retainAll(b);
        int shorter = Math.min(a.size(), b.size());
        int longer = Math.max(a.size(), b.size());
        return new TextOverlap(
                (double) common.size() / shorter,
                (double) shorter / longer,
                (double) common.size() / (a.size() + b.size() - common.size()),
                ourWords,
                theirWords);
    }

    /** Whether both texts are long enough for the text to be a signal. */
    public boolean enough() {
        return words >= MIN_WORDS && otherWords >= MIN_WORDS;
    }

    private static void requireShare(double value, String name) {
        if (!(value >= 0 && value <= 1)) {
            throw new IllegalArgumentException(name + " must be from 0 to 1, not " + value);
        }
    }
}
