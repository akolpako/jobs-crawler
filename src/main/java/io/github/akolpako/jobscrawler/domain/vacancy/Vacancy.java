package io.github.akolpako.jobscrawler.domain.vacancy;

import io.github.akolpako.jobscrawler.domain.config.TitleRules;
import io.github.akolpako.jobscrawler.domain.config.TitleVerdict;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria.Mark;
import io.github.akolpako.jobscrawler.domain.evaluation.CriteriaVersion;
import io.github.akolpako.jobscrawler.domain.evaluation.Evaluation;
import io.github.akolpako.jobscrawler.domain.evaluation.FilterResult;
import io.github.akolpako.jobscrawler.domain.evaluation.FilterResult.Verdict;
import io.github.akolpako.jobscrawler.domain.evaluation.FilterVerdict;
import io.github.akolpako.jobscrawler.domain.evaluation.Quotes;
import io.github.akolpako.jobscrawler.domain.evaluation.Rating;
import io.github.akolpako.jobscrawler.domain.evaluation.RatingRejection;
import io.github.akolpako.jobscrawler.domain.evaluation.RatingVerdict;
import io.github.akolpako.jobscrawler.domain.evaluation.RejectReason;
import io.github.akolpako.jobscrawler.domain.evaluation.RuleBreach;
import io.github.akolpako.jobscrawler.domain.evaluation.SystemFlag;
import io.github.akolpako.jobscrawler.domain.place.CityPlaces;
import io.github.akolpako.jobscrawler.domain.shared.Actor;
import io.github.akolpako.jobscrawler.domain.shared.IllegalTransitionException;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import io.github.akolpako.jobscrawler.domain.shared.Texts;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

/**
 * A job posting and its way through the pipeline. Status changes go through the methods of this class,
 * each one appends to {@link #history()}; a change the current status does not allow throws
 * {@link IllegalStateException}.
 */
// Every status change of a vacancy and the data it carries go through this one aggregate, which reached the limit of
// statements with the rule moving the paths of an applied vacancy's preparation. Splitting it, the evaluation rules
// apart from the user's decisions, is a change of its own, not part of a rule added to it.
@SuppressWarnings("PMD.NcssCount")
public final class Vacancy {

    /**
     * The shortest translation, as a share of the original's length, that is still a translation and not a summary.
     * English runs about a tenth shorter than German or French.
     */
    public static final double MIN_TRANSLATION_SHARE = 0.5;

    /** The statuses of a vacancy that passed the hard rules, which the agent translates. */
    public static final Set<VacancyStatus> TRANSLATABLE = Set.of(
            VacancyStatus.PASSED,
            VacancyStatus.NEW,
            VacancyStatus.SHORTLISTED,
            VacancyStatus.PREPARING,
            VacancyStatus.PREPARED,
            VacancyStatus.APPLIED,
            VacancyStatus.REJECTED,
            VacancyStatus.CLOSED);

    /** The statuses in which the employer's taking a vacancy down matters: a vacancy in them {@link #close closes}. */
    public static final Set<VacancyStatus> CLOSABLE = Collections.unmodifiableSet(EnumSet.of(
            VacancyStatus.DISCOVERED,
            VacancyStatus.NEW,
            VacancyStatus.SHORTLISTED,
            VacancyStatus.PREPARING,
            VacancyStatus.PREPARED));

    /** The statuses in which the user works on a vacancy, which a merge does not take away. */
    private static final Set<VacancyStatus> IN_USER_WORK =
            Set.of(VacancyStatus.SHORTLISTED, VacancyStatus.PREPARING, VacancyStatus.PREPARED, VacancyStatus.APPLIED);

    /** System flags that come from the company and are worked out again whenever the vacancy becomes new. */
    private static final Set<String> COMPANY_FLAGS =
            Set.of(SystemFlag.ALREADY_APPLIED.key(), SystemFlag.REAPPLY_WAIT.key());

    private final @Nullable String id;
    private @Nullable String companyId;
    private final @Nullable String company;
    private final String role;
    private final @Nullable String city;
    private final List<SourceRef> sources;
    private Attrs attrs;
    private final List<StatusChange> history;
    private final List<DecisionNote> decisions;
    private @Nullable String text;
    private VacancyState state;
    private Evaluation evaluation;
    private @Nullable Lease lease;
    private @Nullable Translation translation;
    private final @Nullable String launchId;
    private @Nullable DuplicateLink duplicateOf;
    private List<String> placeIds;
    private boolean watched;
    private final @Nullable Long version;

    private Vacancy(
            @Nullable String id,
            @Nullable String companyId,
            @Nullable String company,
            String role,
            @Nullable String city,
            List<SourceRef> sources,
            @Nullable String text,
            Attrs attrs,
            VacancyState state,
            Evaluation evaluation,
            List<StatusChange> history,
            List<DecisionNote> decisions,
            @Nullable Lease lease,
            @Nullable Translation translation,
            @Nullable String launchId,
            @Nullable DuplicateLink duplicateOf,
            List<String> placeIds,
            boolean watched,
            @Nullable Long version) {
        this.id = id;
        this.companyId = companyId;
        this.company = company;
        this.role = Texts.requireNonBlank(role, "role");
        this.city = city;
        this.sources = new ArrayList<>(sources);
        this.text = text;
        this.attrs = Objects.requireNonNull(attrs, "attrs");
        this.state = Objects.requireNonNull(state, "state");
        this.evaluation = Objects.requireNonNull(evaluation, "evaluation");
        this.history = new ArrayList<>(history);
        this.decisions = new ArrayList<>(decisions);
        this.lease = lease;
        this.translation = translation;
        this.launchId = launchId;
        this.duplicateOf = duplicateOf;
        this.placeIds = List.copyOf(placeIds);
        this.watched = watched;
        this.version = version;
        if (this.sources.isEmpty()) {
            throw new IllegalArgumentException("A vacancy needs at least one source");
        }
    }

    /**
     * Creates a vacancy from a search card: {@link VacancyStatus#DISCOVERED} when the title passes the rules,
     * {@link VacancyStatus#TITLE_REJECTED} otherwise, with the fail word that rejected it.
     * It has no id until it is saved.
     *
     * @param companyId the stored company of the card; {@code null} when the posting hides the employer
     */
    public static Vacancy discover(VacancyCard card, TitleRules rules, @Nullable String companyId, Instant now) {
        return discover(card, rules, companyId, null, now);
    }

    /**
     * Creates a vacancy from a search card found by a start of the collector; see
     * {@link #discover(VacancyCard, TitleRules, String, Instant)}.
     *
     * @param launchId the start of the collector that found the card; {@code null} outside a collection
     */
    public static Vacancy discover(
            VacancyCard card, TitleRules rules, @Nullable String companyId, @Nullable String launchId, Instant now) {
        TitleVerdict verdict = rules.check(card.role());
        VacancyState state = verdict.passed()
                ? VacancyState.of(VacancyStatus.DISCOVERED)
                : new VacancyState.TitleRejected(verdict.failWord());
        SourceRef source =
                new SourceRef(card.source(), card.externalId(), card.url(), card.postedAt(), now, null, card.logoUrl());
        return new Vacancy(
                null,
                companyId,
                card.company(),
                card.role(),
                card.city(),
                List.of(source),
                null,
                card.attrs(),
                state,
                Evaluation.NONE,
                List.of(new StatusChange(now, null, state.status(), Actor.SYSTEM, List.of(), null)),
                List.of(),
                null,
                null,
                launchId,
                null,
                List.of(),
                false,
                null);
    }

    /**
     * Gives the vacancy the places its city stands for, as the spelling of the city is marked; empty while it is
     * not recognised.
     */
    public void locate(List<String> places) {
        placeIds = List.copyOf(places);
    }

    /** Rebuilds a stored vacancy. For repositories only. */
    public static Vacancy restore(VacancySnapshot stored) {
        return new Vacancy(
                Objects.requireNonNull(stored.id(), "id"),
                stored.companyId(),
                stored.company(),
                stored.role(),
                stored.city(),
                stored.sources(),
                stored.text(),
                stored.attrs(),
                stored.state(),
                stored.evaluation(),
                stored.history(),
                stored.decisions(),
                stored.lease(),
                stored.translation(),
                stored.launchId(),
                stored.duplicateOf(),
                stored.placeIds(),
                stored.watched(),
                stored.version());
    }

    /**
     * Hands the vacancy out in an evaluation batch. Stored with the version check, so of two batches taking it at
     * once only one succeeds.
     *
     * @throws IllegalTransitionException when the vacancy does not wait in the lease's queue
     */
    public void lease(Lease lease) {
        requireStatus(lease.queue());
        this.lease = lease;
    }

    /** Ends the lease: the verdict came, or the batch was dropped. */
    public void releaseLease() {
        lease = null;
    }

    /** Whether the vacancy carries the lease of batch {@code batchId}, live or not. */
    public boolean leasedTo(String batchId) {
        Lease current = lease;
        return current != null && current.batchId().equals(batchId);
    }

    /** Whether a live lease holds the vacancy in its current status, see {@link Lease#live}. */
    public boolean leased(Instant now, int activeCriteria) {
        Lease current = lease;
        return current != null && current.live(status(), now, activeCriteria);
    }

    /**
     * Applies changed title rules to a {@link VacancyStatus#TITLE_REJECTED} vacancy: one that now passes goes back to
     * {@link VacancyStatus#DISCOVERED} and loses its fail word, one still rejected gets the fail word that rejects it
     * now.
     *
     * @return {@code true} when the vacancy changed: it passes now, or another word rejects it
     */
    public boolean reconsiderTitle(TitleRules rules, Instant now) {
        requireStatus(VacancyStatus.TITLE_REJECTED);
        TitleVerdict verdict = rules.check(role);
        if (verdict.passed()) {
            moveTo(VacancyStatus.DISCOVERED, Actor.SYSTEM, now);
            return true;
        }
        String word = verdict.failWord();
        if (Objects.equals(word, titleMatch().orElse(null))) {
            return false;
        }
        state = new VacancyState.TitleRejected(word);
        return true;
    }

    /** Whether {@link #reconsiderTitle} would change the vacancy, without changing it. */
    public boolean titleOutdated(TitleRules rules) {
        return rules.outdated(role, titleMatch().orElse(null));
    }

    /** What is known about the card of a {@link VacancyStatus#DISCOVERED} vacancy; empty while it is not judged. */
    public Optional<CardMark> cardMark() {
        return state instanceof VacancyState.Discovered(CardMark card) ? Optional.ofNullable(card) : Optional.empty();
    }

    /**
     * Records the advice of the card check on a {@link VacancyStatus#DISCOVERED} vacancy. Neither the status nor the
     * history changes.
     *
     * @throws IllegalStateException when the user returned the vacancy: its card is not judged
     */
    public void judgeCard(CardAdvice advice, int criteriaVersion, Instant now) {
        requireJudgeableCard();
        state = new VacancyState.Discovered(new CardMark.Judged(advice, criteriaVersion, now));
    }

    /**
     * Records that the card of a {@link VacancyStatus#DISCOVERED} vacancy fails hard rules. A rule counts only when
     * its quote is in what the card shows ({@link CardCheck}) and the rejection does not rest on a place the rule
     * allows ({@link #restsOnAllowedPlace}); the other rules are kept as unconfirmed. With at least one rule that
     * counts the vacancy is {@link VacancyStatus#FILTERED} without a text; otherwise it waits for its text behind the
     * others ({@link CardAdvice#LATER}).
     *
     * @param places what the city of the vacancy stands for
     * @return whether the vacancy was rejected
     * @throws InvalidValueException when a rule is not a hard rule that rejects
     * @throws IllegalStateException when the user returned the vacancy: its card is not judged
     */
    public boolean rejectByCard(List<RuleBreach> rules, CriteriaVersion criteria, CityPlaces places, Instant now) {
        requireJudgeableCard();
        List<RuleBreach> confirmed = new ArrayList<>();
        List<RuleBreach> unconfirmed = new ArrayList<>();
        for (RuleBreach rule : rules) {
            criteria.criteria().requireRejecting(rule.criterion());
            if (!CardCheck.shows(this, rule.quote(), places)
                    || restsOnAllowedPlace(rule, criteria.criteria(), places)) {
                unconfirmed.add(rule);
            } else if (confirmed.stream().noneMatch(named -> named.criterion().equals(rule.criterion()))) {
                confirmed.add(rule);
            }
        }
        if (confirmed.isEmpty()) {
            judgeCard(CardAdvice.LATER, criteria.version(), now);
            return false;
        }
        FilterResult filter = FilterResult.rejectedByCard(confirmed, unconfirmed);
        evaluation = new Evaluation.Screened(filter, List.of(), List.of(), criteria.version(), now);
        moveTo(VacancyStatus.FILTERED, Actor.BUILT_IN, now);
        return true;
    }

    /**
     * Stores the downloaded plain text and moves a {@link VacancyStatus#DISCOVERED} vacancy to
     * {@link VacancyStatus#FETCHED}. The text is stored once and never replaced. Facts that came with the text fill
     * only the facts the search card left empty.
     */
    public void attachText(String text, Attrs textAttrs, Instant now) {
        Texts.requireNonBlank(text, "text");
        Objects.requireNonNull(textAttrs, "textAttrs");
        requireStatus(VacancyStatus.DISCOVERED);
        this.text = text;
        this.attrs = attrs.orElse(textAttrs);
        moveTo(VacancyStatus.FETCHED, Actor.SYSTEM, now);
    }

    /**
     * Records the hard rules' verdict on a {@link VacancyStatus#FETCHED} vacancy. A rule of a rejection counts only
     * when its quote is in the vacancy ({@link #quoted(String, CityPlaces)}) and the rejection does not rest on a place the rule allows
     * ({@link #restsOnAllowedPlace}); any other rule is kept as unconfirmed. With at least one rule that counts the
     * vacancy is {@link VacancyStatus#FILTERED}; otherwise it is {@link VacancyStatus#PASSED}, and each reason a rule
     * was not taken adds its flag: {@link SystemFlag#QUOTE_NOT_FOUND}, {@link SystemFlag#PLACE_IN_ALLOWED_COUNTRY}.
     *
     * @param places what the city of the vacancy stands for
     * @throws InvalidValueException when the verdict names a hard rule or a mark the criteria do not have
     */
    public void acceptFilter(FilterVerdict verdict, CriteriaVersion criteria, CityPlaces places, Instant now) {
        acceptFilter(verdict, criteria, places, Actor.AGENT, now);
    }

    /**
     * Records the verdict as {@link #acceptFilter(FilterVerdict, CriteriaVersion, CityPlaces, Instant)} does.
     *
     * @param by {@link Actor#AGENT} or {@link Actor#BUILT_IN}, the one the history names
     */
    public void acceptFilter(
            FilterVerdict verdict, CriteriaVersion criteria, CityPlaces places, Actor by, Instant now) {
        requireStatus(VacancyStatus.FETCHED);
        Objects.requireNonNull(text, "a fetched vacancy has a text");
        Criteria rules = criteria.criteria();
        rules.requireMarks(verdict.marks());
        Set<SystemFlag> doubts = EnumSet.noneOf(SystemFlag.class);
        List<RuleBreach> confirmed = new ArrayList<>();
        List<RuleBreach> unconfirmed = new ArrayList<>();
        for (RuleBreach rule : verdict.rules()) {
            rules.requireRejecting(rule.criterion());
            Optional<SystemFlag> doubt = doubtOf(rule, rules, places);
            (doubt.isEmpty() ? confirmed : unconfirmed).add(rule);
            doubt.ifPresent(doubts::add);
        }
        FilterResult filter = FilterResult.judged(confirmed, unconfirmed);
        List<String> flags = confirmed.isEmpty() ? keys(doubts) : List.of();
        evaluation = new Evaluation.Screened(filter, verdict.marks(), flags, criteria.version(), now);
        moveTo(filter.rules().isEmpty() ? VacancyStatus.PASSED : VacancyStatus.FILTERED, by, now);
    }

    /**
     * Records the rating of a {@link VacancyStatus#PASSED} vacancy and makes it {@link VacancyStatus#NEW}.
     * The marks of the filter stage and of the verdict both count; an {@value Criteria#OTHER} mark of the rating replaces the
     * one of the filter stage. The server scores the rating and checks the quotes of its minuses against the text
     * ({@link Criteria#rate(RatingVerdict, String)}).
     *
     * @param companyFlags {@link SystemFlag#ALREADY_APPLIED} and {@link SystemFlag#REAPPLY_WAIT} as they apply now
     * @throws InvalidValueException when the verdict names a plus, minus or mark the criteria do not have
     * @throws IllegalTransitionException    when the vacancy was filtered with another criteria version
     */
    public void rate(RatingVerdict verdict, CriteriaVersion criteria, Set<SystemFlag> companyFlags, Instant now) {
        rate(verdict, criteria, companyFlags, Actor.AGENT, now);
    }

    /**
     * Records the rating as {@link #rate(RatingVerdict, CriteriaVersion, Set, Instant)} does.
     *
     * @param by {@link Actor#AGENT} or {@link Actor#BUILT_IN}, the one the history names
     */
    public void rate(
            RatingVerdict verdict, CriteriaVersion criteria, Set<SystemFlag> companyFlags, Actor by, Instant now) {
        requireStatus(VacancyStatus.PASSED);
        Evaluation.Judged judged = requireFilteredWith(criteria);
        Rating rating = criteria.criteria().rate(verdict, text);
        boolean ratingOther = verdict.marks().stream().anyMatch(mark -> Criteria.OTHER.equals(mark.key()));
        List<Mark> marks = Stream.concat(
                        evaluation.marks().stream().filter(mark -> !ratingOther || !Criteria.OTHER.equals(mark.key())),
                        verdict.marks().stream())
                .toList();
        List<String> flags = new ArrayList<>(filterFlags());
        flags.addAll(keys(companyFlags));
        evaluation = new Evaluation.Rated(judged.filter(), rating, marks, flags, judged.criteriaVersion(), now);
        moveTo(VacancyStatus.NEW, by, now);
    }

    /**
     * Records the rating's finding that a {@link VacancyStatus#PASSED} vacancy fails a hard rule after all:
     * it becomes {@link VacancyStatus#FILTERED}, with the rating as the step that judged the hard rules. Unlike step
     * 2a, a quote that is not in the vacancy, or a rejection that rests on a place the rule allows
     * ({@link #restsOnAllowedPlace}), is refused: the rating can rate the vacancy instead.
     *
     * @param places what the city of the vacancy stands for
     * @throws InvalidValueException when the criterion is not a hard rule that rejects, the quote is not in the
     *                                  vacancy ({@link #quoted(String, CityPlaces)}) or the rejection rests on a place the rule allows
     * @throws IllegalTransitionException    when the vacancy was filtered with another criteria version
     */
    public void rejectAtRating(RatingRejection rejection, CriteriaVersion criteria, CityPlaces places, Instant now) {
        rejectAtRating(rejection, criteria, places, Actor.AGENT, now);
    }

    /**
     * Filters the vacancy out as {@link #rejectAtRating(RatingRejection, CriteriaVersion, CityPlaces, Instant)} does.
     *
     * @param by {@link Actor#AGENT} or {@link Actor#BUILT_IN}, the one the history names
     */
    public void rejectAtRating(
            RatingRejection rejection, CriteriaVersion criteria, CityPlaces places, Actor by, Instant now) {
        requireStatus(VacancyStatus.PASSED);
        Evaluation.Judged judged = requireFilteredWith(criteria);
        Criteria rules = criteria.criteria();
        rules.requireRejecting(rejection.criterion());
        if (!quoted(rejection.quote(), places)) {
            throw new InvalidValueException(VacancyRefusal.QUOTE_NOT_FOUND.with(rejection.quote()));
        }
        if (restsOnAllowedPlace(rejection.breach(), rules, places)) {
            String label = rules.hardRule(rejection.criterion())
                    .map(Criteria.HardRule::label)
                    .orElse(rejection.criterion());
            throw new InvalidValueException(VacancyRefusal.PLACE_IN_ALLOWED_COUNTRY.with(rejection.quote(), label));
        }
        FilterResult filter =
                new FilterResult(Verdict.REJECT, List.of(rejection.breach()), List.of(), FilterResult.Step.RATING);
        evaluation = new Evaluation.Screened(filter, evaluation.marks(), filterFlags(), judged.criteriaVersion(), now);
        moveTo(VacancyStatus.FILTERED, by, now);
    }

    /**
     * Whether {@code quote} is in the vacancy after normalisation ({@link Quotes}): in the text, the role, the city or
     * the company name. The country and the kind of employment are sometimes only in the role or the city.
     *
     * @param places what the city of the vacancy stands for; a city that gets no place holds no quote
     */
    public boolean quoted(String quote, CityPlaces places) {
        return Stream.of(text, role, places.judgedCity(city), company)
                .filter(Objects::nonNull)
                .anyMatch(field -> Quotes.foundIn(quote, field));
    }

    /** Why a rejection by {@code rule} is not taken; empty when it counts. */
    private Optional<SystemFlag> doubtOf(RuleBreach rule, Criteria criteria, CityPlaces places) {
        String quote = Objects.requireNonNull(rule.quote(), "a verdict's rule has a quote");
        if (!quoted(quote, places)) {
            return Optional.of(SystemFlag.QUOTE_NOT_FOUND);
        }
        if (restsOnAllowedPlace(rule, criteria, places)) {
            return Optional.of(SystemFlag.PLACE_IN_ALLOWED_COUNTRY);
        }
        return Optional.empty();
    }

    /**
     * Whether a rejection by {@code rule} rests on a place the rule allows: its quote is in the city of the vacancy,
     * and every place of the vacancy lies in a country the rule names ({@link Criteria.HardRule#allowsAll}). A city
     * is no reason to reject by a country it lies in; a quote the city does not hold, such as an office abroad
     * named in the text, still counts.
     */
    private boolean restsOnAllowedPlace(RuleBreach rule, Criteria criteria, CityPlaces places) {
        String quote = rule.quote();
        String where = city;
        return quote != null
                && where != null
                && Quotes.foundIn(quote, where)
                && criteria.hardRule(rule.criterion())
                        .filter(hard -> hard.allowsAll(places.countries()))
                        .isPresent();
    }

    /**
     * Filters out a vacancy waiting for the text or the evaluation because the user blocked its company:
     * {@link VacancyStatus#FILTERED} with the criterion {@link Criteria.HardRule#COMPANY_BLOCKED}.
     */
    public void filterOutBlocked(Instant now) {
        requireStatus(VacancyStatus.DISCOVERED, VacancyStatus.FETCHED, VacancyStatus.PASSED);
        evaluation = new Evaluation.CompanyBlocked(now);
        moveTo(VacancyStatus.FILTERED, Actor.SYSTEM, now);
    }

    /**
     * Returns a vacancy filtered out by a blocked company when the block is lifted: to
     * {@link VacancyStatus#DISCOVERED} when it has no text yet, to {@link VacancyStatus#FETCHED} otherwise.
     */
    public void unblock(Instant now) {
        if (!companyBlocked()) {
            throw new IllegalTransitionException(VacancyRefusal.NOT_COMPANY_BLOCKED.with(String.valueOf(id)));
        }
        evaluation = Evaluation.NONE;
        moveTo(text == null ? VacancyStatus.DISCOVERED : VacancyStatus.FETCHED, Actor.SYSTEM, now);
    }

    /**
     * Sends an evaluated vacancy back to the hard filters: after the criteria changed, or when the user returns a
     * filtered one. A {@link VacancyStatus#PASSED}, {@link VacancyStatus#NEW} or {@link VacancyStatus#FILTERED}
     * vacancy loses its evaluation and becomes {@link VacancyStatus#FETCHED}; one filtered out by a blocked company
     * waits for the block to be lifted instead. A vacancy filtered out by its card has no text yet and becomes
     * {@link VacancyStatus#DISCOVERED}: returned by the server, its card is judged again, returned on the user's
     * behalf, never ({@link CardMark.UserReturned}).
     */
    public void returnToEvaluation(Actor by, Instant now) {
        requireStatus(VacancyStatus.PASSED, VacancyStatus.NEW, VacancyStatus.FILTERED);
        if (companyBlocked()) {
            throw new IllegalTransitionException(VacancyRefusal.WAITS_FOR_COMPANY.with(String.valueOf(id)));
        }
        evaluation = Evaluation.NONE;
        if (text != null) {
            moveTo(VacancyStatus.FETCHED, by, now);
            return;
        }
        CardMark mark = by == Actor.SYSTEM ? null : new CardMark.UserReturned(now);
        moveTo(new VacancyState.Discovered(mark), by, now);
    }

    /** The user wants to apply to a {@link VacancyStatus#NEW} vacancy. */
    public void shortlist(Actor by, Instant now) {
        requireStatus(VacancyStatus.NEW);
        moveTo(VacancyStatus.SHORTLISTED, by, now);
    }

    /**
     * A vacancy of a watched company that has just been rated for the first time goes on the watch list. Only the
     * first rating counts: a vacancy that waited for a decision before keeps what it has, so a rating again does not
     * undo the user's Watch or Unwatch, and a later change of the company's watch does not move it.
     *
     * @throws IllegalStateException when the vacancy is not {@link VacancyStatus#NEW}
     */
    public void watchWithCompany() {
        if (status() != VacancyStatus.NEW) {
            throw new IllegalStateException("Vacancy " + id + " is not rated: its company's watch does not apply");
        }
        if (history.stream().filter(change -> change.to() == VacancyStatus.NEW).count() == 1) {
            watched = true;
        }
    }

    /**
     * The user puts a rated {@link VacancyStatus#NEW} vacancy on the watch list: the review shows it there instead of
     * its band, with the same rating.
     *
     * @throws IllegalTransitionException when the vacancy is not new
     */
    public void watch() {
        requireStatus(VacancyStatus.NEW);
        watched = true;
    }

    /**
     * The user takes a rated {@link VacancyStatus#NEW} vacancy off the watch list: it is back in its band without a
     * new rating.
     *
     * @throws IllegalTransitionException when the vacancy is not new
     */
    public void unwatch() {
        requireStatus(VacancyStatus.NEW);
        watched = false;
    }

    /**
     * The user takes a decision back: a {@link VacancyStatus#SHORTLISTED} vacancy, or a {@link VacancyStatus#REJECTED}
     * one turned down before its application was prepared, waits for a decision again with its rating. The reason of
     * a rejection goes; the history keeps the decision and its return.
     *
     * @throws IllegalTransitionException when the vacancy is in another status or its application was prepared
     */
    public void backToReview(Actor by, Instant now) {
        if (!state.goesBackToReview()) {
            throw new IllegalTransitionException(
                    VacancyRefusal.NOT_BACK_TO_REVIEW.with(String.valueOf(id), VacancyStatusName.of(status())));
        }
        moveTo(VacancyStatus.NEW, by, now);
    }

    /**
     * The user turns down a vacancy waiting for a decision or for the application. The vacancy keeps the reason's key
     * and label, so it reads the same after the criteria change.
     */
    public void reject(RejectReason reason, Actor by, Instant now) {
        Objects.requireNonNull(reason, "reason");
        requireStatus(VacancyStatus.NEW, VacancyStatus.SHORTLISTED, VacancyStatus.PREPARING, VacancyStatus.PREPARED);
        moveTo(
                new VacancyState.Rejected(
                        reason.key(), reason.label(), preparation().orElse(null)),
                by,
                now);
    }

    /** The user sent the application to a vacancy that was shortlisted, in preparation or prepared. */
    public void markApplied(Actor by, Instant now) {
        requireStatus(VacancyStatus.SHORTLISTED, VacancyStatus.PREPARING, VacancyStatus.PREPARED);
        moveTo(new VacancyState.Applied(preparation().orElse(null)), by, now);
    }

    /**
     * The files of an {@link VacancyStatus#APPLIED} vacancy moved: its preparation takes the paths its application
     * took, by the rules of {@link Preparation#relocated}, so a CV check whose file left the files is dropped. A vacancy
     * applied to without a preparation stays as it is: its paths live only in the application. Neither the status
     * nor the history changes.
     *
     * @throws IllegalTransitionException when the vacancy is not applied to
     */
    public void relocatePreparation(@Nullable String notePath, List<FileRef> files) {
        requireStatus(VacancyStatus.APPLIED);
        Preparation current = preparation().orElse(null);
        if (current != null) {
            state = new VacancyState.Applied(current.relocated(notePath, files));
        }
    }

    /**
     * Stores the agent's translation of the text into {@code targetLanguage}, or that the text is in that language
     * already (equal languages without a text); a later one replaces it. The text itself does not change. Only a
     * vacancy that passed the hard rules is translated: one in a band or waiting for the rating.
     *
     * @param sourceLanguage the language of the text, an ISO 639-1 code
     * @param targetLanguage the key of a main language the text is translated into
     * @param translated     {@code null} for a text in the target language already
     * @throws IllegalTransitionException    when the vacancy has no text or did not pass the hard rules
     * @throws InvalidValueException when a language is not a code or the target not a main language, the translation
     *                                  is missing for different languages or given for equal ones, or it is so much
     *                                  shorter than the text that it is a summary ({@link #MIN_TRANSLATION_SHARE})
     */
    public void translate(String sourceLanguage, String targetLanguage, @Nullable String translated, Instant now) {
        requireStatus(TRANSLATABLE.toArray(VacancyStatus[]::new));
        String original = Objects.requireNonNull(text, "a vacancy past the hard rules has a text");
        translation = Translation.of(sourceLanguage, targetLanguage, translated, original, now);
    }

    /** Adds the user's note; a note changes nothing else and is allowed in every status. */
    public void addDecision(String note, Instant now) {
        decisions.add(new DecisionNote(now, note));
    }

    /**
     * The employer took the vacancy down: before its text was downloaded, or while the user has not finished with it.
     */
    public void close(Instant now) {
        requireStatus(CLOSABLE.toArray(VacancyStatus[]::new));
        moveTo(new VacancyState.Closed(preparation().orElse(null), ClosedReason.TAKEN_DOWN), Actor.SYSTEM, now);
    }

    /**
     * No site showed the vacancy waiting for its text for long enough: it closes without a request to a site, as
     * {@link ClosedReason#UNSEEN}.
     */
    public void closeUnseen(Instant now) {
        requireStatus(VacancyStatus.DISCOVERED);
        moveTo(new VacancyState.Closed(null, ClosedReason.UNSEEN), Actor.SYSTEM, now);
    }

    /**
     * A search shows a vacancy closed as {@link ClosedReason#UNSEEN} again: it waits for its text again.
     *
     * @throws IllegalStateException when the vacancy is not closed as unseen
     */
    public void reopenSeen(Instant now) {
        if (closedReason().filter(ClosedReason.UNSEEN::equals).isEmpty()) {
            throw new IllegalStateException("Vacancy " + id + " is not closed as unseen");
        }
        moveTo(VacancyStatus.DISCOVERED, Actor.SYSTEM, now);
    }

    /** Why the vacancy closed; empty unless it is {@link VacancyStatus#CLOSED}. */
    public Optional<ClosedReason> closedReason() {
        return state instanceof VacancyState.Closed closed ? Optional.of(closed.reason()) : Optional.empty();
    }

    /**
     * Site {@code source} took its posting of the vacancy down; a posting already taken down stays as it was. The
     * status does not change: a vacancy closes when every posting of its group is gone ({@link VacancyGroup}).
     *
     * @throws IllegalArgumentException when the vacancy was not found on {@code source}
     */
    public void takePostingDown(String source, Instant now) {
        if (sources.stream().noneMatch(ref -> ref.source().equals(source))) {
            throw new IllegalArgumentException("Vacancy " + id + " was not found on " + source);
        }
        sources.replaceAll(ref -> ref.source().equals(source) && !ref.gone() ? ref.takenDown(now) : ref);
    }

    /** Links the vacancy to another one it may repeat; a later link replaces it. */
    public void linkDuplicate(DuplicateLink link) {
        if (link.vacancyId().equals(id)) {
            throw new InvalidValueException(VacancyRefusal.SELF_DUPLICATE.with(String.valueOf(id)));
        }
        duplicateOf = link;
    }

    /**
     * The user says the vacancy does not repeat the linked one.
     *
     * @throws IllegalTransitionException when the vacancy is linked to no duplicate
     */
    public void notDuplicate() {
        if (duplicateOf == null) {
            throw new IllegalTransitionException(VacancyRefusal.NOT_LINKED.with(String.valueOf(id)));
        }
        duplicateOf = null;
    }

    /**
     * The vacancy repeats vacancy {@code primaryId} and becomes a part of it ({@link VacancyStatus#MERGED}): it keeps
     * its postings, text and notes, leaves the review and the evaluation and loses its link to a possible duplicate.
     * A merged vacancy merged again moves over to the new primary; merged into the same one again, it stays as it is.
     * The caller names the primary of the group, never a merged vacancy.
     *
     * @throws InvalidValueException      when {@code primaryId} is this vacancy
     * @throws IllegalTransitionException when the user works on the vacancy: shortlisted, being prepared, prepared or
     *                                    applied to
     */
    public void mergeInto(String primaryId, Actor by, Instant now) {
        if (primaryId.equals(id)) {
            throw new InvalidValueException(VacancyRefusal.SELF_MERGE.with(String.valueOf(id)));
        }
        if (IN_USER_WORK.contains(status())) {
            throw new IllegalTransitionException(
                    VacancyRefusal.IN_USER_WORK.with(String.valueOf(id), VacancyStatusName.of(status())));
        }
        if (mergedInto().filter(primaryId::equals).isPresent()) {
            return;
        }
        duplicateOf = null;
        lease = null;
        moveTo(new VacancyState.Merged(primaryId), by, now);
    }

    /**
     * The user says a {@link VacancyStatus#MERGED} vacancy is not the same as its primary: it leaves the group with no
     * link left ({@link #mergeInto} dropped it) and is evaluated anew, {@link VacancyStatus#FETCHED}, or {@link VacancyStatus#DISCOVERED} when it was
     * merged before its text came.
     *
     * @throws IllegalTransitionException when the vacancy is not merged
     */
    public void split(Actor by, Instant now) {
        requireStatus(VacancyStatus.MERGED);
        evaluation = Evaluation.NONE;
        moveTo(text == null ? VacancyStatus.DISCOVERED : VacancyStatus.FETCHED, by, now);
    }

    /** The primary of a {@link VacancyStatus#MERGED} vacancy; empty in any other status. */
    public Optional<String> mergedInto() {
        return state instanceof VacancyState.Merged(String primaryId) ? Optional.of(primaryId) : Optional.empty();
    }

    /**
     * Moves the evaluation over to {@code criteria}, which differ from the vacancy's version at most in the weights
     * ({@link Criteria#sameRulesAs}): the vacancy needs no new evaluation, only a new score. The pluses and minuses
     * stay, a rating is scored with the new weights. The status, the history and {@code evaluatedAt} do not change.
     *
     * @throws IllegalTransitionException when the vacancy was not evaluated with criteria
     */
    public void adoptCriteria(CriteriaVersion criteria) {
        evaluation = evaluation
                .adoptedBy(criteria)
                .orElseThrow(() -> new IllegalTransitionException(
                        VacancyRefusal.NOT_EVALUATED_WITH_CRITERIA.with(String.valueOf(id))));
    }

    /** Whether the vacancy has a rating stored before scores that still needs one. */
    public boolean unscored() {
        return evaluation instanceof Evaluation.Rated rated && rated.rating().unscored();
    }

    /** Whether the vacancy is filtered out because its company is blocked. */
    public boolean companyBlocked() {
        return status() == VacancyStatus.FILTERED && evaluation instanceof Evaluation.CompanyBlocked;
    }

    /** The earliest publication date of its sources; {@code null} when no source gives one. */
    public @Nullable LocalDate postedAt() {
        return sources.stream()
                .map(SourceRef::postedAt)
                .filter(Objects::nonNull)
                .min(Comparator.naturalOrder())
                .orElse(null);
    }

    /** When the vacancy was first stored: the first entry of its history. */
    public Instant discoveredAt() {
        return history.getFirst().at();
    }

    /** System flags of the hard rules, which stay until the vacancy goes back to evaluation. */
    private List<String> filterFlags() {
        return evaluation.flags().stream()
                .filter(flag -> SystemFlag.isSystem(flag) && !COMPANY_FLAGS.contains(flag))
                .toList();
    }

    private static List<String> keys(Collection<SystemFlag> flags) {
        return flags.stream().sorted().map(SystemFlag::key).toList();
    }

    private void requireJudgeableCard() {
        requireStatus(VacancyStatus.DISCOVERED);
        if (cardMark().filter(CardMark.UserReturned.class::isInstance).isPresent()) {
            throw new IllegalStateException("The user returned vacancy " + id + ": its card is not judged");
        }
    }

    private Evaluation.Judged requireFilteredWith(CriteriaVersion criteria) {
        if (!(evaluation instanceof Evaluation.Judged judged) || judged.criteriaVersion() != criteria.version()) {
            throw new IllegalTransitionException(VacancyRefusal.FILTERED_WITH_OTHER_CRITERIA.with(
                    String.valueOf(id),
                    String.valueOf(evaluation.findCriteriaVersion().orElse(null)),
                    criteria.version()));
        }
        return judged;
    }

    private Evaluation.Judged requireJudged() {
        if (!(evaluation instanceof Evaluation.Judged judged)) {
            throw new IllegalTransitionException(VacancyRefusal.NOT_JUDGED.with(String.valueOf(id)));
        }
        return judged;
    }

    private void requireStatus(VacancyStatus... expected) {
        if (!Arrays.asList(expected).contains(status())) {
            throw new IllegalTransitionException(VacancyRefusal.UNEXPECTED_STATUS.with(
                    String.valueOf(id), VacancyStatusName.of(status()), VacancyStatusName.listOf(List.of(expected))));
        }
    }

    private void moveTo(VacancyStatus to, Actor by, Instant now) {
        moveTo(VacancyState.of(to), by, now);
    }

    private void moveTo(VacancyState to, Actor by, Instant now) {
        List<String> rules = to.status() == VacancyStatus.FILTERED
                ? evaluation.findFilter().map(FilterResult::ruleKeys).orElse(List.of())
                : List.of();
        ClosedReason reason = to instanceof VacancyState.Closed closed ? closed.reason() : null;
        history.add(new StatusChange(now, status(), to.status(), by, rules, reason));
        state = to;
    }

    /** {@code null} until the vacancy is saved. */
    public @Nullable String id() {
        return id;
    }

    /** The stored company; {@code null} when the posting hides the employer. */
    public @Nullable String companyId() {
        return companyId;
    }

    /** The company as the posting names it; {@code null} when the posting hides the employer. */
    public @Nullable String company() {
        return company;
    }

    public String role() {
        return role;
    }

    /**
     * Refuses a verdict whose role is not this vacancy's: an agent that mixes up the ids of a batch names the role
     * of another vacancy. The refusal does not print the real role, or the agent would copy it and keep the verdict.
     */
    public void requireRole(String given) {
        if (!Quotes.same(given, role)) {
            throw new InvalidValueException(VacancyRefusal.ROLE_MISMATCH.with());
        }
    }

    public @Nullable String city() {
        return city;
    }

    public List<SourceRef> sources() {
        return List.copyOf(sources);
    }

    /** Plain text of the posting; {@code null} until {@link #attachText(String, Attrs, Instant)}. */
    public @Nullable String text() {
        return text;
    }

    public Attrs attrs() {
        return attrs;
    }

    public VacancyStatus status() {
        return state.status();
    }

    /** The status with what only that status has. */
    public VacancyState state() {
        return state;
    }

    public Evaluation evaluation() {
        return evaluation;
    }

    /** Why the user turned the vacancy down; empty unless it is {@link VacancyStatus#REJECTED}. */
    public Optional<VacancyState.Rejected> rejection() {
        return state instanceof VacancyState.Rejected rejected ? Optional.of(rejected) : Optional.empty();
    }

    public List<StatusChange> history() {
        return List.copyOf(history);
    }

    /** The user's notes, oldest first. */
    public List<DecisionNote> decisions() {
        return List.copyOf(decisions);
    }

    /** The last evaluation lease; {@code null} when there was none or it was released. It may have run out. */
    public @Nullable Lease lease() {
        return lease;
    }

    /**
     * The fail word of the title rules that rejected a {@link VacancyStatus#TITLE_REJECTED} vacancy, as the rules
     * spell it; empty in any other status, and for a rejected title that has no pass word at all.
     */
    public Optional<String> titleMatch() {
        return state instanceof VacancyState.TitleRejected(String failWord)
                ? Optional.ofNullable(failWord)
                : Optional.empty();
    }

    /** The preparation of the application; empty until the vacancy was {@link VacancyStatus#PREPARING}. */
    public Optional<Preparation> preparation() {
        return switch (state) {
            case VacancyState.Preparing preparing -> Optional.of(preparing.preparation());
            case VacancyState.Prepared prepared -> Optional.of(prepared.preparation());
            case VacancyState.Applied applied -> Optional.ofNullable(applied.preparation());
            case VacancyState.Rejected rejected -> Optional.ofNullable(rejected.preparation());
            case VacancyState.Closed closed -> Optional.ofNullable(closed.preparation());
            case VacancyState.Plain _, VacancyState.Discovered _, VacancyState.TitleRejected _, VacancyState.Merged _ ->
                Optional.empty();
        };
    }

    /**
     * The agent's translation of the text, or the mark that the text is in the target language already; {@code null}
     * until the agent translated it, and for a vacancy rated before translations.
     */
    public @Nullable Translation translation() {
        return translation;
    }

    /**
     * The start of the collector that found the vacancy; {@code null} for a vacancy stored before launches existed and one found
     * outside a collection.
     */
    public @Nullable String launchId() {
        return launchId;
    }

    /**
     * Moves the vacancy to another stored company, when the user merges two records of one company. The
     * status does not change: the caller carries the company's block over.
     */
    public void moveToCompany(String companyId) {
        this.companyId = Texts.requireNonBlank(companyId, "companyId");
    }

    /**
     * The vacancy this one may repeat, see {@link DuplicateLink}; {@code null} when none was found or the user said it
     * is not a duplicate.
     */
    public @Nullable DuplicateLink duplicateOf() {
        return duplicateOf;
    }

    /**
     * Whether the vacancy is on the watch list: rated first while its company was watched, or put there by the
     * user. It is kept through the decisions that follow, so a decision taken back returns the vacancy to the watch
     * list.
     */
    public boolean watched() {
        return watched;
    }

    /** The places its city stands for; empty while the spelling of the city is not recognised, or means remote. */
    public List<String> placeIds() {
        return placeIds;
    }

    /**
     * The optimistic lock version of the stored vacancy: a write of an older version is refused.
     * {@code null} until the vacancy is saved.
     */
    public @Nullable Long version() {
        return version;
    }
}
