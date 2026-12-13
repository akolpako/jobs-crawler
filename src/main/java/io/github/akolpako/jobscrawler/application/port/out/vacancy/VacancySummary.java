package io.github.akolpako.jobscrawler.application.port.out.vacancy;

import io.github.akolpako.jobscrawler.domain.evaluation.Criteria.Mark;
import io.github.akolpako.jobscrawler.domain.evaluation.Rating;
import io.github.akolpako.jobscrawler.domain.evaluation.RuleBreach;
import io.github.akolpako.jobscrawler.domain.evaluation.Score;
import io.github.akolpako.jobscrawler.domain.vacancy.Attrs;
import io.github.akolpako.jobscrawler.domain.vacancy.SourceRef;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * A stored vacancy without its text and history, as lists show it.
 *
 * @param company    {@code null} when the posting hides the employer
 * @param companyId  {@code null} when the posting hides the employer
 * @param city       {@code null} when the source does not give one
 * @param placeIds   the places of the city; empty while its spelling is not recognised
 * @param postedAt   the earliest date of its sources; {@code null} when no source gives one
 * @param rating          the rating; {@code null} until the vacancy is rated
 * @param criteriaVersion the criteria version of its last evaluation; {@code null} until the agent judged it
 * @param rules      the hard rules that filtered it out, {@code company_blocked} included, each with its quote and what
 *                   the rater found; empty otherwise
 * @param marks      the agent's marks; empty when there are none
 * @param flags      keys of the system flags; empty when there are none
 * @param titleMatch the fail word that rejected the title; {@code null} otherwise
 * @param watched    the vacancy is on the watch list
 * @param closedAt   when the vacancy was closed; {@code null} unless it is {@code closed}
 * @param shortlistedAt when the user last shortlisted it, also after they took that back; {@code null} when they never
 *                      did
 */
public record VacancySummary(
        String id,
        @Nullable String company,
        @Nullable String companyId,
        String role,
        @Nullable String city,
        List<String> placeIds,
        VacancyStatus status,
        List<SourceRef> sources,
        Attrs attrs,
        @Nullable LocalDate postedAt,
        @Nullable Rating rating,
        @Nullable Integer criteriaVersion,
        List<RuleBreach> rules,
        List<Mark> marks,
        List<String> flags,
        @Nullable String titleMatch,
        boolean watched,
        @Nullable Instant closedAt,
        @Nullable Instant shortlistedAt) {

    public VacancySummary {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(role, "role");
        Objects.requireNonNull(status, "status");
        placeIds = List.copyOf(placeIds);
        sources = List.copyOf(sources);
        rules = List.copyOf(rules);
        marks = List.copyOf(marks);
        flags = List.copyOf(flags);
        Objects.requireNonNull(attrs, "attrs");
    }

    /** The keys of the hard rules that filtered it out. */
    public List<String> ruleKeys() {
        return rules.stream().map(RuleBreach::criterion).toList();
    }

    /** The keys of the agent's marks, {@code other} for its own words. */
    public List<String> markKeys() {
        return marks.stream().map(Mark::key).toList();
    }

    /**
     * What the rater found for each hard rule that filtered it out, by the rule's key, in the order of the rules; a
     * rule without words is left out.
     */
    public Map<String, String> rulesFound() {
        Map<String, String> found = new LinkedHashMap<>();
        for (RuleBreach rule : rules) {
            String words = rule.found();
            if (words != null) {
                found.put(rule.criterion(), words);
            }
        }
        return found;
    }

    /** The band of the score; {@code null} until the vacancy is rated. */
    public @Nullable String group() {
        Rating rated = rating;
        return rated == null ? null : rated.group();
    }

    /** The score from 0 to 100; {@code null} until the vacancy is rated, and for a rating stored before scores. */
    public @Nullable Integer score() {
        Rating rated = rating;
        Score scored = rated == null ? null : rated.score();
        return scored == null ? null : scored.value();
    }
}
