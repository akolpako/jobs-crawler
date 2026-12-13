package io.github.akolpako.jobscrawler.application.port.in.vacancy;

import io.github.akolpako.jobscrawler.domain.evaluation.Criteria.Rule;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * What the evaluation of a listed vacancy says in words, by the criteria version it was made with: the same pluses,
 * minuses and marks as its review row.
 *
 * @param plus      the rating's pluses with their texts and weights; empty until rated
 * @param minus     the rating's minuses with their texts and weights, the server's ones included; empty until rated
 * @param marks     the agent's marks in words, without the server's own flags
 * @param breakdown the score and its parts, each part named as its chip, by what the text shows when the rater said so;
 *                  {@code null} without a score
 */
public record EvaluationWords(
        List<Rule> plus,
        List<Rule> minus,
        List<String> marks,
        @Nullable String breakdown) {

    public EvaluationWords {
        plus = List.copyOf(plus);
        minus = List.copyOf(minus);
        marks = List.copyOf(marks);
    }
}
