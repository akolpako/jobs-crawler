package io.github.akolpako.jobscrawler.domain.fixture;

import io.github.akolpako.jobscrawler.domain.evaluation.Band;
import io.github.akolpako.jobscrawler.domain.evaluation.CriteriaVersion;
import io.github.akolpako.jobscrawler.domain.evaluation.FilterResult.Verdict;
import io.github.akolpako.jobscrawler.domain.evaluation.FilterVerdict;
import io.github.akolpako.jobscrawler.domain.evaluation.RatingVerdict;
import io.github.akolpako.jobscrawler.domain.evaluation.RejectReason;
import io.github.akolpako.jobscrawler.domain.place.CityPlaces;
import io.github.akolpako.jobscrawler.domain.shared.Actor;
import io.github.akolpako.jobscrawler.domain.vacancy.Attrs;
import io.github.akolpako.jobscrawler.domain.vacancy.Preparation;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyCard;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyState;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * An unsaved vacancy started by {@link Journeys} and led through the pipeline by the domain's own transitions, each a
 * minute after the one before unless {@link #at} moves the time. A step from further back walks the steps before it
 * first: {@code shortlisted()} on a discovered vacancy fetches, passes and rates it. Its history is what the server
 * would have written. Titles pass {@link VacancyCardFixture#RULES} unless they contain {@value #FAIL_WORD}.
 */
public final class Journey {

    public static final String FAIL_WORD = VacancyCardFixture.FAIL_WORD;
    public static final CriteriaVersion CRITERIA =
            CriteriaFixture.create().firstVersion(Instant.parse("2026-01-01T00:00:00Z"));

    /** The id a vacancy gets when an older version's step rebuilds it; {@code StoredVacancies} stores it anew. */
    static final String LEGACY_ID = "journey-legacy";

    /** The statuses the user rejects a vacancy from without rating it first. */
    private static final Set<VacancyStatus> DECIDABLE =
            Set.of(VacancyStatus.NEW, VacancyStatus.SHORTLISTED, VacancyStatus.PREPARING, VacancyStatus.PREPARED);

    private Vacancy vacancy;
    private Instant at;

    private Journey(Vacancy vacancy, Instant at) {
        this.vacancy = vacancy;
        this.at = at;
    }

    /** A card stored at {@code at}: discovered, or title rejected when its role contains {@value #FAIL_WORD}. */
    static Journey discovered(VacancyCard card, @Nullable String companyId, Instant at) {
        return new Journey(Vacancy.discover(card, VacancyCardFixture.RULES, companyId, at), at);
    }

    /** The next step happens at {@code next}. */
    public Journey at(Instant next) {
        this.at = next;
        return this;
    }

    private Instant step() {
        Instant now = at;
        at = at.plus(Duration.ofMinutes(1));
        return now;
    }

    public Journey companyBlocked() {
        vacancy.filterOutBlocked(step());
        return this;
    }

    public Journey fetched() {
        vacancy.attachText(VacancyFixture.TEXT, Attrs.NONE, step());
        return this;
    }

    public Journey passed() {
        if (vacancy.status() == VacancyStatus.DISCOVERED) {
            fetched();
        }
        vacancy.acceptFilter(
                new FilterVerdict(Verdict.PASS, List.of(), List.of()), CRITERIA, CityPlaces.UNRECOGNISED, step());
        return this;
    }

    /** Filtered out by the hard rule {@code criterion}, quoting the text. */
    public Journey filtered(String criterion) {
        if (vacancy.status() == VacancyStatus.DISCOVERED) {
            fetched();
        }
        vacancy.acceptFilter(
                new FilterVerdict(
                        Verdict.REJECT, List.of(FilterResultFixture.rule(criterion, "German is a plus")), List.of()),
                CRITERIA,
                CityPlaces.UNRECOGNISED,
                step());
        return this;
    }

    /**
     * Rated into band green (pluses 1, 2 and 3, score 84), yellow (plus 2, score 68) or red (minuses 1 and 2, score
     * 26) by the domain under {@link CriteriaFixture}; {@link VacancyFixture#rated} gives other scores.
     */
    public Journey rated(Band band) {
        if (vacancy.status() != VacancyStatus.PASSED) {
            passed();
        }
        RatingVerdict verdict = switch (band) {
            case GREEN -> new RatingVerdict(List.of(1, 2, 3), List.of(), List.of(), "Lead.");
            case YELLOW -> new RatingVerdict(List.of(2), List.of(), List.of(), "Java.");
            case RED -> new RatingVerdict(List.of(), List.of(1, 2), List.of(), "Consulting.");
        };
        vacancy.rate(verdict, CRITERIA, Set.of(), step());
        return this;
    }

    /** The user puts the rated vacancy on the watch list. */
    public Journey watched() {
        vacancy.watch();
        return this;
    }

    public Journey shortlisted() {
        if (vacancy.status() != VacancyStatus.NEW) {
            rated(Band.GREEN);
        }
        vacancy.shortlist(Actor.USER, step());
        return this;
    }

    /**
     * In preparation, as an older version of the skill recorded it: nothing in the domain starts a preparation any
     * more, so the vacancy is rebuilt the way such a document reads.
     */
    public Journey preparing() {
        if (vacancy.status() != VacancyStatus.SHORTLISTED) {
            shortlisted();
        }
        Instant now = step();
        return legacy(new VacancyState.Preparing(new Preparation(now, "/notes/a.md", List.of())), now);
    }

    /** Prepared, as an older version of the skill recorded it; see {@link #preparing}. */
    public Journey prepared() {
        if (vacancy.status() != VacancyStatus.PREPARING) {
            preparing();
        }
        Preparation started = vacancy.preparation().orElseThrow();
        return legacy(new VacancyState.Prepared(started), step());
    }

    /** Applied by the user; shortlisted first unless it is already shortlisted or in preparation. */
    public Journey applied() {
        VacancyStatus status = vacancy.status();
        if (status != VacancyStatus.SHORTLISTED
                && status != VacancyStatus.PREPARING
                && status != VacancyStatus.PREPARED) {
            shortlisted();
        }
        vacancy.markApplied(Actor.USER, step());
        return this;
    }

    /**
     * Rejected by the user for the reason with this key, labelled as the key reads; from {@code new} or from
     * shortlisted up to prepared, rated yellow first when it is not rated yet.
     */
    public Journey rejected(String reason) {
        return rejected(new RejectReason(reason, RejectReason.labelOf(reason)));
    }

    /**
     * Rejected by the user; from {@code new} or from shortlisted up to prepared, rated yellow first when it is not rated
     * yet.
     */
    public Journey rejected(RejectReason reason) {
        if (!DECIDABLE.contains(vacancy.status())) {
            rated(Band.YELLOW);
        }
        vacancy.reject(reason, Actor.USER, step());
        return this;
    }

    /** The user takes the vacancy off the watch list. */
    public Journey unwatched() {
        vacancy.unwatch();
        return this;
    }

    /** The user sends the vacancy back to the agent: it is fetched again, without its evaluation. */
    public Journey returnedToEvaluation() {
        vacancy.returnToEvaluation(Actor.USER, step());
        return this;
    }

    /** The user takes the decision back: a shortlisted or rejected vacancy waits in Review again. */
    public Journey backToReview() {
        vacancy.backToReview(Actor.USER, step());
        return this;
    }

    /** Merged into vacancy {@code primaryId} when its text came. */
    public Journey merged(String primaryId) {
        if (vacancy.status() == VacancyStatus.DISCOVERED) {
            fetched();
        }
        vacancy.mergeInto(primaryId, Actor.SYSTEM, step());
        return this;
    }

    /** Split off by the user from the vacancy it was merged into. */
    public Journey split() {
        vacancy.split(Actor.USER, step());
        return this;
    }

    /** Closed by the employer in the vacancy's current status. */
    public Journey closed() {
        vacancy.close(step());
        return this;
    }

    /** Closed because no search showed it while it waited for its text. */
    public Journey closedUnseen() {
        vacancy.closeUnseen(step());
        return this;
    }

    public Vacancy vacancy() {
        return vacancy;
    }

    /** The vacancy as it is, under another id: how {@code StoredVacancies} stores one an older version's step rebuilt. */
    public Vacancy vacancyWithId(String id, long version) {
        return LegacyVacancies.withId(vacancy, id, version);
    }

    private Journey legacy(VacancyState next, Instant now) {
        vacancy = LegacyVacancies.movedTo(vacancy, next, now, LEGACY_ID);
        return this;
    }
}
