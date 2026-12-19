package io.github.akolpako.jobscrawler.domain.evaluation;

import io.github.akolpako.jobscrawler.domain.evaluation.Criteria.Mark;
import io.github.akolpako.jobscrawler.domain.shared.Texts;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * What the rating agent found in a vacancy text, before the server scores it.
 *
 * @param plus        numbers of the plus rules that apply
 * @param minus       numbers of the minus rules that apply
 * @param marks       hard rules the text leaves unclear about, and {@value Criteria#OTHER} with the agent's text
 * @param summary     one line on what applied
 * @param minusQuotes the passages of the text that show the minuses, at most one per minus; a minus may have
 *                    none, such as one found by what the text leaves out
 * @param plusFound   what the text shows for the pluses, at most one per plus; a plus may have none
 * @param minusFound  what the text shows for the minuses, at most one per minus; a minus may have none
 */
public record RatingVerdict(
        List<Integer> plus,
        List<Integer> minus,
        List<Mark> marks,
        String summary,
        List<MinusQuote> minusQuotes,
        List<Finding> plusFound,
        List<Finding> minusFound) {

    private static final Set<String> FILLERS =
            Set.of("placeholder", "tbd", "tba", "todo", "n/a", "n.a", "na", "none", "null", "summary", "xxx");
    private static final Pattern AROUND_WORDS = Pattern.compile("^[^\\p{L}\\p{N}]+|[^\\p{L}\\p{N}]+$");

    public RatingVerdict {
        plus = List.copyOf(plus);
        minus = List.copyOf(minus);
        marks = List.copyOf(marks);
        Texts.requireNonBlank(summary, "summary");
        minusQuotes = List.copyOf(minusQuotes);
        plusFound = List.copyOf(plusFound);
        minusFound = List.copyOf(minusFound);
    }

    /**
     * Whether this stands where a summary belongs and says nothing: it has no letter, or all of it, whatever its case
     * and the signs around it, is a word such as {@code placeholder} or {@code tbd}. A sentence that holds such a
     * word is not one. For what comes in only: a stored rating is read with any summary it has.
     */
    public static boolean isFillerSummary(String summary) {
        return summary.codePoints().noneMatch(Character::isLetter)
                || FILLERS.contains(AROUND_WORDS.matcher(summary).replaceAll("").toLowerCase(Locale.ROOT));
    }

    /** A verdict without findings. */
    public RatingVerdict(
            List<Integer> plus, List<Integer> minus, List<Mark> marks, String summary, List<MinusQuote> minusQuotes) {
        this(plus, minus, marks, summary, minusQuotes, List.of(), List.of());
    }

    /** A verdict without quotes of its minuses and without findings. */
    public RatingVerdict(List<Integer> plus, List<Integer> minus, List<Mark> marks, String summary) {
        this(plus, minus, marks, summary, List.of());
    }
}
