package io.github.akolpako.jobscrawler.domain.evaluation;

import io.github.akolpako.jobscrawler.domain.evaluation.Criteria.Mark;
import io.github.akolpako.jobscrawler.domain.evaluation.FilterResult.Verdict;
import io.github.akolpako.jobscrawler.domain.shared.Texts;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * What the evaluation found out about a vacancy so far, one type per stage it reached: a rating exists only after the
 * hard rules, and the criteria version only where criteria judged. Going back to evaluation clears it.
 */
public sealed interface Evaluation {

    Evaluation NONE = new NotEvaluated();

    /**
     * The agent's marks: hard rules the text leaves unclear about and the built-in {@value Criteria#OTHER}
     * with its text, without repeats; they do not change the score.
     */
    List<Mark> marks();

    /** Keys of the {@link SystemFlag}s the server set, without repeats. */
    List<String> flags();

    /** The outcome of the hard rules; empty until they ran or the company was found blocked. */
    default Optional<FilterResult> findFilter() {
        return switch (this) {
            case NotEvaluated _ -> Optional.empty();
            case CompanyBlocked blocked -> Optional.of(blocked.filter());
            case Judged judged -> Optional.of(judged.filter());
        };
    }

    /** The rating; empty until the vacancy is rated. */
    default Optional<Rating> findRating() {
        return this instanceof Rated rated ? Optional.of(rated.rating()) : Optional.empty();
    }

    /** The criteria version the vacancy was filtered with; empty until then and for a vacancy of a blocked company. */
    default Optional<Integer> findCriteriaVersion() {
        return this instanceof Judged judged ? Optional.of(judged.criteriaVersion()) : Optional.empty();
    }

    /** The last change of the evaluation; empty when there is none. */
    default Optional<Instant> findEvaluatedAt() {
        return switch (this) {
            case NotEvaluated _ -> Optional.empty();
            case CompanyBlocked blocked -> Optional.of(blocked.evaluatedAt());
            case Judged judged -> Optional.of(judged.evaluatedAt());
        };
    }

    /**
     * The evaluation moved over to {@code criteria}, which differ from its version at most in the weights: the
     * pluses and minuses stay, a rating is scored with the new weights. Empty when no criteria judged it.
     */
    default Optional<Evaluation> adoptedBy(CriteriaVersion criteria) {
        return switch (this) {
            case Rated rated ->
                Optional.of(new Rated(
                        rated.filter(),
                        criteria.criteria().rescore(rated.rating()),
                        rated.marks(),
                        rated.flags(),
                        criteria.version(),
                        rated.evaluatedAt()));
            case Screened screened ->
                Optional.of(new Screened(
                        screened.filter(),
                        screened.marks(),
                        screened.flags(),
                        criteria.version(),
                        screened.evaluatedAt()));
            case NotEvaluated _, CompanyBlocked _ -> Optional.empty();
        };
    }

    /** Not evaluated yet, or sent back to evaluation. */
    record NotEvaluated() implements Evaluation {

        @Override
        public List<Mark> marks() {
            return List.of();
        }

        @Override
        public List<String> flags() {
            return List.of();
        }
    }

    /** Filtered out before the text was read: the user blocked the company. No criteria judged it. */
    record CompanyBlocked(Instant evaluatedAt) implements Evaluation {

        public CompanyBlocked {
            Objects.requireNonNull(evaluatedAt, "evaluatedAt");
        }

        public FilterResult filter() {
            return FilterResult.COMPANY_BLOCKED;
        }

        @Override
        public List<Mark> marks() {
            return List.of();
        }

        @Override
        public List<String> flags() {
            return List.of();
        }
    }

    /** Judged by the hard rules of one criteria version, rated or not. */
    sealed interface Judged extends Evaluation {

        FilterResult filter();

        int criteriaVersion();

        Instant evaluatedAt();
    }

    /**
     * Judged by the hard rules and not rated: waiting for the rating, or filtered out by the filter stage or by the rating.
     */
    record Screened(FilterResult filter, List<Mark> marks, List<String> flags, int criteriaVersion, Instant evaluatedAt)
            implements Judged {

        public Screened {
            Objects.requireNonNull(filter, "filter");
            Objects.requireNonNull(evaluatedAt, "evaluatedAt");
            if (filter.companyBlocked()) {
                throw new IllegalArgumentException("A blocked company's vacancy is not judged by criteria");
            }
            marks = distinct(marks);
            flags = requireFlags(flags);
        }
    }

    /** Passed the hard rules and rated. */
    record Rated(
            FilterResult filter,
            Rating rating,
            List<Mark> marks,
            List<String> flags,
            int criteriaVersion,
            Instant evaluatedAt)
            implements Judged {

        public Rated {
            Objects.requireNonNull(filter, "filter");
            Objects.requireNonNull(rating, "rating");
            Objects.requireNonNull(evaluatedAt, "evaluatedAt");
            if (filter.verdict() != Verdict.PASS) {
                throw new IllegalArgumentException("Only a vacancy that passed the hard rules is rated");
            }
            marks = distinct(marks);
            flags = requireFlags(flags);
        }
    }

    private static <T> List<T> distinct(List<T> values) {
        return values.stream().distinct().toList();
    }

    private static List<String> requireFlags(List<String> flags) {
        List<String> distinct = distinct(flags);
        distinct.forEach(flag -> Texts.requireNonBlank(flag, "flag"));
        return distinct;
    }
}
