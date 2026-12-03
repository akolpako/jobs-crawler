package io.github.akolpako.jobscrawler.domain.evaluation;

import io.github.akolpako.jobscrawler.domain.evaluation.Criteria.Mark;
import io.github.akolpako.jobscrawler.domain.shared.Texts;
import java.util.List;

/**
 * What the rating agent found in a vacancy text, before the server scores it.
 *
 * @param plus        numbers of the plus rules that apply
 * @param minus       numbers of the minus rules that apply
 * @param marks       hard rules the text leaves unclear about, and {@value Criteria#OTHER} with the agent's text
 * @param summary     one line on what applied
 * @param minusQuotes the passages of the text that show the minuses, at most one per minus; a minus may have
 *                    none, such as one found by what the text leaves out
 */
public record RatingVerdict(
        List<Integer> plus, List<Integer> minus, List<Mark> marks, String summary, List<MinusQuote> minusQuotes) {

    public RatingVerdict {
        plus = List.copyOf(plus);
        minus = List.copyOf(minus);
        marks = List.copyOf(marks);
        Texts.requireNonBlank(summary, "summary");
        minusQuotes = List.copyOf(minusQuotes);
    }

    /** A verdict without quotes of its minuses. */
    public RatingVerdict(List<Integer> plus, List<Integer> minus, List<Mark> marks, String summary) {
        this(plus, minus, marks, summary, List.of());
    }
}
