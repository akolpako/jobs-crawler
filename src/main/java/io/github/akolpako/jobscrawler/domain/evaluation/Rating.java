package io.github.akolpako.jobscrawler.domain.evaluation;

import io.github.akolpako.jobscrawler.domain.shared.Texts;
import java.util.List;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

/**
 * The rating of a vacancy as stored: the agent's pluses and minuses with the server's minuses added, the score the
 * server worked out from their weights and the band of the score.
 *
 * @param group        the {@link Band} key of the score; a rating stored before scores keeps its old group until a
 *                     schema step scores it, one of a watched company stored before such were rated
 *                     {@value #LEGACY_WATCH}
 * @param plus         plus numbers, ascending, without repeats
 * @param minus        minus numbers, ascending, without repeats
 * @param score        {@code null} for a rating stored before scores and in the {@value #LEGACY_WATCH} group
 * @param minusQuotes  the rating's quotes of its minuses that the server found in the text, in the order of
 *                     the minuses; empty for a rating stored before minus quotes
 * @param missedQuotes the rating's quotes of its minuses that are not in the text: kept to show the agent and to look
 *                     into, never marked in the text
 */
public record Rating(
        String group,
        List<Integer> plus,
        List<Integer> minus,
        String summary,
        @Nullable Score score,
        List<MinusQuote> minusQuotes,
        List<MinusQuote> missedQuotes) {

    /**
     * The group older servers gave a watched company's vacancy instead of rating it, without pluses, minuses or score.
     * A schema step sends those {@code new} back to the rating; the others keep it, and it is never scored.
     */
    public static final String LEGACY_WATCH = "watch";

    public Rating {
        Texts.requireNonBlank(group, "group");
        plus = List.copyOf(plus);
        minus = List.copyOf(minus);
        Texts.requireNonBlank(summary, "summary");
        if (score != null && !score.band().key().equals(group)) {
            throw new IllegalArgumentException(
                    "Score " + score.value() + " is in band " + score.band().key() + ", not " + group);
        }
        minusQuotes = List.copyOf(minusQuotes);
        missedQuotes = List.copyOf(missedQuotes);
        for (MinusQuote quote : concat(minusQuotes, missedQuotes)) {
            if (!minus.contains(quote.n())) {
                throw new IllegalArgumentException(
                        "A quote of minus " + quote.n() + ", which the rating does not have");
            }
        }
    }

    /** A rating without quotes of its minuses. */
    public Rating(String group, List<Integer> plus, List<Integer> minus, String summary, @Nullable Score score) {
        this(group, plus, minus, summary, score, List.of(), List.of());
    }

    /** A rating with its score, in the band of the score, without quotes of its minuses. */
    public static Rating scored(List<Integer> plus, List<Integer> minus, String summary, Score score) {
        return new Rating(score.band().key(), plus, minus, summary, score);
    }

    /** The same pluses, minuses, summary and quotes with another score. */
    public Rating withScore(List<Integer> minus, Score score) {
        return new Rating(
                score.band().key(),
                plus,
                minus,
                summary,
                score,
                minusQuotes.stream().filter(quote -> minus.contains(quote.n())).toList(),
                missedQuotes.stream().filter(quote -> minus.contains(quote.n())).toList());
    }

    private static List<MinusQuote> concat(List<MinusQuote> first, List<MinusQuote> second) {
        return Stream.concat(first.stream(), second.stream()).toList();
    }

    /** Whether the rating needs a score: it was stored before scores, and not in the {@value #LEGACY_WATCH} group. */
    public boolean unscored() {
        return score == null && !legacyWatch();
    }

    /** Whether an older server put the vacancy in the {@value #LEGACY_WATCH} group instead of rating it. */
    public boolean legacyWatch() {
        return LEGACY_WATCH.equals(group);
    }
}
