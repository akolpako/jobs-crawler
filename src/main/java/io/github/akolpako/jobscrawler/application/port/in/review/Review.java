package io.github.akolpako.jobscrawler.application.port.in.review;

import io.github.akolpako.jobscrawler.domain.company.Company;
import io.github.akolpako.jobscrawler.domain.evaluation.Breakdown;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria.HardRule;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria.Mark;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria.Rule;
import io.github.akolpako.jobscrawler.domain.evaluation.Evaluation;
import io.github.akolpako.jobscrawler.domain.evaluation.Rating;
import io.github.akolpako.jobscrawler.domain.evaluation.Score;
import io.github.akolpako.jobscrawler.domain.evaluation.SystemFlag;
import io.github.akolpako.jobscrawler.domain.run.Run;
import io.github.akolpako.jobscrawler.domain.vacancy.DuplicateLink;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * Everything the review shows at once.
 *
 * @param criteriaVersion       the active version; {@code null} until criteria are saved
 * @param lists                 the bands green, yellow and red, then the watch list; a list without rows is kept, its
 *                              counter shows zero
 * @param duplicates            the pairs that may be one vacancy, for the user to merge or keep apart
 * @param rejected              the vacancies the user turned down lately, the latest rejection first, for the user to
 *                              take a decision back
 * @param lastCollects          the last collect run of each configured source that has one, by source id
 * @param applicationsThisMonth applications sent this calendar month
 * @param applicationsTotal     applications sent so far
 */
public record Review(
        @Nullable Integer criteriaVersion,
        List<ReviewList> lists,
        Duplicates duplicates,
        ReviewList rejected,
        List<Run> lastCollects,
        int applicationsThisMonth,
        int applicationsTotal) {

    /** The key of the list of watched companies' vacancies. */
    public static final String WATCH_LIST = "watch";

    /** The key of the list of possible duplicates. */
    public static final String DUPLICATES_LIST = "duplicates";

    /** The key of the list of vacancies rejected lately. */
    public static final String REJECTED_LIST = "rejected";

    public Review {
        lists = List.copyOf(lists);
        Objects.requireNonNull(duplicates, "duplicates");
        Objects.requireNonNull(rejected, "rejected");
        lastCollects = List.copyOf(lastCollects);
    }

    /**
     * @param key  the band key, {@value #WATCH_LIST} or {@value #REJECTED_LIST}
     * @param rule the band's scores in words
     * @param rows best first: the higher score, then the freshest
     */
    public record ReviewList(String key, String name, String rule, List<ReviewRow> rows) {

        public ReviewList {
            Objects.requireNonNull(key, "key");
            Objects.requireNonNull(name, "name");
            Objects.requireNonNull(rule, "rule");
            rows = List.copyOf(rows);
        }
    }

    /**
     * A vacancy with what its numbers and keys mean in the criteria it was rated by.
     *
     * @param company  {@code null} when the posting hides the employer or the company is not stored
     * @param plus     the rating's pluses with their texts and weights
     * @param minus    the rating's minuses with their texts and weights, the server's ones included
     * @param flags    the agent's marks, then system flags
     * @param redFlags the company's red flags that count today
     */
    public record ReviewRow(
            Vacancy vacancy,
            @Nullable Company company,
            List<Rule> plus,
            List<Rule> minus,
            List<ReviewFlag> flags,
            List<Company.RedFlag> redFlags) {

        public ReviewRow {
            Objects.requireNonNull(vacancy, "vacancy");
            plus = List.copyOf(plus);
            minus = List.copyOf(minus);
            flags = List.copyOf(flags);
            redFlags = List.copyOf(redFlags);
        }

        /**
         * The score and its parts, such as {@code +2 Role scope, +3 Stack, -1 Commute = 4, 67/100}: each plus and
         * minus with its weight and the name of its rule; {@code null} without a score.
         */
        public @Nullable String breakdown() {
            Rating rating = vacancy.evaluation().findRating().orElse(null);
            Score score = rating == null ? null : rating.score();
            return score == null ? null : Breakdown.text(score, plus, minus);
        }
    }

    /**
     * The doubtful pairs of the review.
     *
     * @param threshold the similarity from which postings on two sites merge on their own, from above 0 to 1
     * @param pairs     the latest found first
     */
    public record Duplicates(String name, String rule, double threshold, List<DuplicatePair> pairs) {

        public Duplicates {
            Objects.requireNonNull(name, "name");
            Objects.requireNonNull(rule, "rule");
            pairs = List.copyOf(pairs);
        }
    }

    /**
     * A vacancy on one site that may repeat an earlier one on another.
     *
     * @param original the vacancy of {@code vacancy.duplicateOf()}
     */
    public record DuplicatePair(Vacancy vacancy, Vacancy original, DuplicateLink link) {

        public DuplicatePair {
            Objects.requireNonNull(vacancy, "vacancy");
            Objects.requireNonNull(original, "original");
            Objects.requireNonNull(link, "link");
        }
    }

    /**
     * A mark or flag of a vacancy with its label.
     *
     * @param key    the key of a hard rule, {@value Criteria#OTHER} or a {@link SystemFlag}
     * @param label  the hard rule's label, the agent's own text of an {@value Criteria#OTHER} mark, or the system
     *               flag's label; the key when the criteria no longer have the rule
     * @param system  a flag of the server (already applied, quote not found, too early to apply again) rather than a
     *                mark of the agent
     * @param unclear what the hard rule calls unclear, which the badge explains itself with; {@code null} for an
     *                {@value Criteria#OTHER} mark, a system flag and a rule the criteria no longer have
     */
    public record ReviewFlag(
            String key,
            String label,
            boolean system,
            @Nullable String unclear) {

        public ReviewFlag {
            Objects.requireNonNull(key, "key");
            Objects.requireNonNull(label, "label");
        }

        /** A system flag, or a mark without the text of its rule. */
        public ReviewFlag(String key, String label, boolean system) {
            this(key, label, system, null);
        }

        /**
         * The agent's marks, then the system flags of an evaluation, labelled by the criteria it was made with.
         *
         * @param ratedBy {@code null} when that version is gone; marks are then labelled by their keys
         */
        public static List<ReviewFlag> of(Evaluation evaluation, @Nullable Criteria ratedBy) {
            List<ReviewFlag> flags = new ArrayList<>();
            for (Mark mark : evaluation.marks()) {
                flags.add(markFlag(mark, ratedBy));
            }
            for (String key : evaluation.flags()) {
                flags.add(new ReviewFlag(
                        key, SystemFlag.byKey(key).map(SystemFlag::label).orElse(key), true));
            }
            return List.copyOf(flags);
        }

        private static ReviewFlag markFlag(Mark mark, @Nullable Criteria ratedBy) {
            String text = mark.text();
            if (text != null) {
                return new ReviewFlag(mark.key(), text, false);
            }
            Optional<HardRule> rule = ratedBy == null ? Optional.empty() : ratedBy.hardRule(mark.key());
            return new ReviewFlag(
                    mark.key(),
                    rule.map(HardRule::label).orElse(mark.key()),
                    false,
                    rule.map(HardRule::unclear).orElse(null));
        }
    }
}
