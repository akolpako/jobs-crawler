package io.github.akolpako.jobscrawler.domain.fixture;

import io.github.akolpako.jobscrawler.domain.evaluation.Band;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria.Mark;
import io.github.akolpako.jobscrawler.domain.evaluation.Evaluation;
import io.github.akolpako.jobscrawler.domain.evaluation.FilterResult;
import io.github.akolpako.jobscrawler.domain.evaluation.Finding;
import io.github.akolpako.jobscrawler.domain.evaluation.Rating;
import io.github.akolpako.jobscrawler.domain.evaluation.RejectReason;
import io.github.akolpako.jobscrawler.domain.evaluation.RuleBreach;
import io.github.akolpako.jobscrawler.domain.evaluation.Score;
import io.github.akolpako.jobscrawler.domain.shared.Actor;
import io.github.akolpako.jobscrawler.domain.vacancy.Attrs;
import io.github.akolpako.jobscrawler.domain.vacancy.CardMark;
import io.github.akolpako.jobscrawler.domain.vacancy.ClosedReason;
import io.github.akolpako.jobscrawler.domain.vacancy.CvCheck;
import io.github.akolpako.jobscrawler.domain.vacancy.DuplicateLink;
import io.github.akolpako.jobscrawler.domain.vacancy.FileRef;
import io.github.akolpako.jobscrawler.domain.vacancy.Lease;
import io.github.akolpako.jobscrawler.domain.vacancy.Preparation;
import io.github.akolpako.jobscrawler.domain.vacancy.SourceRef;
import io.github.akolpako.jobscrawler.domain.vacancy.StatusChange;
import io.github.akolpako.jobscrawler.domain.vacancy.Translation;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancySnapshot;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyState;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * A stored vacancy in any status; an unsaved one comes from {@link Vacancy#discover}. The status methods set what a
 * vacancy in that status has: a text from {@link #fetched()} on, a filter verdict, a rating.
 */
public final class VacancyFixture {

    public static final Instant DISCOVERED_AT = Instant.parse("2026-11-14T08:00:00Z");
    public static final Instant EVALUATED_AT = Instant.parse("2026-11-14T09:00:00Z");
    public static final String PLUS_1_FOUND = "Staff scope";
    public static final String MINUS_2_FOUND = "Client placements";
    public static final String TEXT = "We build payment systems in Java and Spring. German is a plus.";

    private String id = "v1";
    private @Nullable String companyId = "company-1";
    private @Nullable String company = "Example AG";
    /** The role of a vacancy that does not set its own. */
    public static final String ROLE = "Senior Software Engineer";

    private String role = ROLE;
    private String source = "jobsch";
    private String externalId = "a1";
    private @Nullable LocalDate postedAt = LocalDate.of(2026, 11, 13);
    private Instant discoveredAt = DISCOVERED_AT;
    private @Nullable String text;
    private VacancyStatus status = VacancyStatus.DISCOVERED;
    private @Nullable FilterResult filter;
    private @Nullable Rating rating;
    private @Nullable Integer criteriaVersion;
    private List<Mark> marks = List.of();
    private List<String> flags = List.of();
    private Instant evaluatedAt = EVALUATED_AT;
    private @Nullable String rejectReason;
    private @Nullable String rejectLabel;
    private @Nullable Lease lease;
    private @Nullable String titleMatch;
    private @Nullable String primaryId;
    private @Nullable Preparation preparation;
    private @Nullable Translation translation;
    private Attrs attrs = Attrs.NONE;
    private @Nullable String launchId;
    private @Nullable Long version = 0L;
    private @Nullable Instant lastSeenAt;
    private @Nullable String logoUrl;
    private final List<SourceRef> otherSources = new ArrayList<>();
    private @Nullable DuplicateLink duplicateOf;
    private @Nullable String city = "Bern";
    private List<String> placeIds = List.of();
    private boolean watched;
    private ClosedReason closedReason = ClosedReason.TAKEN_DOWN;
    private @Nullable CardMark cardMark;

    private VacancyFixture() {}

    public static VacancyFixture create() {
        return new VacancyFixture();
    }

    public VacancyFixture withId(String id) {
        this.id = id;
        return this;
    }

    /** Also sets the source's external id, so that two vacancies with different ids do not share a source. */
    public VacancyFixture withIdAndSource(String id) {
        this.id = id;
        this.externalId = id;
        return this;
    }

    public VacancyFixture withLease(@Nullable Lease lease) {
        this.lease = lease;
        return this;
    }

    public VacancyFixture withLaunchId(@Nullable String launchId) {
        this.launchId = launchId;
        return this;
    }

    /** The stored version; {@code 0} unless set. */
    public VacancyFixture withVersion(@Nullable Long version) {
        this.version = version;
        return this;
    }

    public VacancyFixture withExternalId(String externalId) {
        this.externalId = externalId;
        return this;
    }

    public VacancyFixture withSource(String source) {
        this.source = source;
        return this;
    }

    /** When the search last listed it; when it was discovered unless set. */
    public VacancyFixture withLastSeenAt(Instant lastSeenAt) {
        this.lastSeenAt = lastSeenAt;
        return this;
    }

    /** The logo the site showed with its own posting. */
    public VacancyFixture withLogoUrl(String logoUrl) {
        this.logoUrl = logoUrl;
        return this;
    }

    /** Also found on {@code source} as {@code externalId}, after its own source. */
    public VacancyFixture alsoOn(String source, String externalId) {
        otherSources.add(new SourceRef(
                source, externalId, "https://" + source + ".example/" + externalId, postedAt, discoveredAt));
        return this;
    }

    public VacancyFixture withDuplicateOf(DuplicateLink duplicateOf) {
        this.duplicateOf = duplicateOf;
        return this;
    }

    public VacancyFixture withCompany(@Nullable String companyId, @Nullable String company) {
        this.companyId = companyId;
        this.company = company;
        return this;
    }

    /** The city as the site wrote it; {@code Bern} unless set. */
    public VacancyFixture withCity(@Nullable String city) {
        this.city = city;
        return this;
    }

    /** The vacancy is on the watch list. */
    public VacancyFixture watched() {
        this.watched = true;
        return this;
    }

    public VacancyFixture withPlaceIds(String... placeIds) {
        this.placeIds = List.of(placeIds);
        return this;
    }

    public VacancyFixture withRole(String role) {
        this.role = role;
        return this;
    }

    public VacancyFixture withPostedAt(@Nullable LocalDate postedAt) {
        this.postedAt = postedAt;
        return this;
    }

    public VacancyFixture withDiscoveredAt(Instant discoveredAt) {
        this.discoveredAt = discoveredAt;
        return this;
    }

    public VacancyFixture withAttrs(Attrs attrs) {
        this.attrs = attrs;
        return this;
    }

    public VacancyFixture withText(String text) {
        this.text = text;
        return this;
    }

    /** Rejected by the title rules for the fail word {@code word}. */
    public VacancyFixture titleRejected(String word) {
        this.titleMatch = word;
        return in(VacancyStatus.TITLE_REJECTED);
    }

    public VacancyFixture withTranslation(@Nullable Translation translation) {
        this.translation = translation;
        return this;
    }

    public VacancyFixture withPreparation(@Nullable Preparation preparation) {
        this.preparation = preparation;
        return this;
    }

    /** A preparation started when the vacancy was discovered, whose only file is the CV file the check is of. */
    public VacancyFixture withCvCheck(CvCheck check) {
        this.preparation =
                new Preparation(discoveredAt, null, List.of(new FileRef(FileRef.Kind.CV, check.file())), check);
        return this;
    }

    /** Rejected for the key alone, as vacancies rejected before 2.23 are stored. */
    public VacancyFixture withLegacyRejectReason(String rejectReason) {
        this.rejectReason = rejectReason;
        return this;
    }

    public VacancyFixture withRejectReason(String rejectReason, String rejectLabel) {
        this.rejectReason = rejectReason;
        this.rejectLabel = rejectLabel;
        return this;
    }

    public VacancyFixture discovered() {
        return in(VacancyStatus.DISCOVERED);
    }

    /** What the check of the card left on a {@code discovered} vacancy; not judged unless set. */
    public VacancyFixture withCardMark(@Nullable CardMark cardMark) {
        this.cardMark = cardMark;
        return this;
    }

    /** Filtered out by the check of the card for {@code criterion}, with no text. */
    public VacancyFixture filteredByCard(String criterion, String quote, int criteriaVersion) {
        in(VacancyStatus.FILTERED);
        this.filter = FilterResult.rejectedByCard(List.of(new RuleBreach(criterion, quote)), List.of());
        this.criteriaVersion = criteriaVersion;
        return this;
    }

    /** The employer took it down before its text was downloaded: {@code closed}, never rated. */
    public VacancyFixture closedBeforeText() {
        return in(VacancyStatus.CLOSED);
    }

    /** No site showed it in its searches while it waited for its text: {@code closed} as unseen, never rated. */
    public VacancyFixture closedUnseen() {
        closedReason = ClosedReason.UNSEEN;
        return in(VacancyStatus.CLOSED);
    }

    public VacancyFixture fetched() {
        if (text == null) {
            text = TEXT;
        }
        return in(VacancyStatus.FETCHED);
    }

    public VacancyFixture passed(int criteriaVersion) {
        return evaluated(VacancyStatus.PASSED, FilterResult.PASSED, null, criteriaVersion);
    }

    public VacancyFixture filteredBy(String criterion, String quote, int criteriaVersion) {
        return filteredBy(List.of(new RuleBreach(criterion, quote)), criteriaVersion);
    }

    /** Passed although the agent named {@code criterion}: its quote is not in the vacancy. */
    public VacancyFixture passedUnconfirmed(String criterion, String quote, int criteriaVersion) {
        return evaluated(
                VacancyStatus.PASSED, FilterResultFixture.passedUnconfirmed(criterion, quote), null, criteriaVersion);
    }

    /** Filtered out by the filter step for every rule of {@code rules}, in that order. */
    public VacancyFixture filteredBy(List<RuleBreach> rules, int criteriaVersion) {
        return evaluated(
                VacancyStatus.FILTERED,
                FilterResultFixture.rejected(rules.toArray(RuleBreach[]::new)),
                null,
                criteriaVersion);
    }

    /** Merged into vacancy {@code primaryId} when its text came, before any evaluation. */
    public VacancyFixture merged(String primaryId) {
        fetched();
        this.status = VacancyStatus.MERGED;
        this.primaryId = primaryId;
        return this;
    }

    /** Filtered out because the company is blocked, before the text was downloaded. */
    public VacancyFixture companyBlocked() {
        in(VacancyStatus.FILTERED);
        this.filter = FilterResult.COMPANY_BLOCKED;
        return this;
    }

    /**
     * Rated into {@code band} with criteria {@code criteriaVersion}: plus 1, no minus, raw score 2 and a score of the
     * band (green 85, yellow 63, red 40). Unlike {@link Journey#rated}, which scores by {@link CriteriaFixture}, only
     * the yellow score is what plus 1 gives there: a stored vacancy needs no score the criteria would give.
     */
    public VacancyFixture rated(Band band, int criteriaVersion) {
        Score score = switch (band) {
            case GREEN -> new Score(2, 85);
            case YELLOW -> new Score(2, 63);
            case RED -> new Score(2, 40);
        };
        return ratedAs(Rating.scored(List.of(1), List.of(), "Lead scope.", score), criteriaVersion);
    }

    /**
     * Rated yellow with criteria {@code criteriaVersion}: plus 1 found as {@value #PLUS_1_FOUND}, minus 2 found as
     * {@value #MINUS_2_FOUND}, raw score 0 and score 53.
     */
    public VacancyFixture ratedWithFindings(int criteriaVersion) {
        return ratedAs(
                new Rating(
                        Band.YELLOW.key(),
                        List.of(1),
                        List.of(2),
                        "Staff role at a consultancy.",
                        new Score(0, 53),
                        List.of(),
                        List.of(),
                        List.of(new Finding(1, PLUS_1_FOUND)),
                        List.of(new Finding(2, MINUS_2_FOUND))),
                criteriaVersion);
    }

    public VacancyFixture ratedAs(Rating rating, int criteriaVersion) {
        return evaluated(VacancyStatus.NEW, FilterResult.PASSED, rating, criteriaVersion);
    }

    /** A {@code new} vacancy of a watched company that an older server put in the watch group instead of rating it. */
    public VacancyFixture legacyWatched(int criteriaVersion) {
        return ratedAs(
                new Rating(Rating.LEGACY_WATCH, List.of(), List.of(), "Watch list until 2026-12-31: LeetCode", null),
                criteriaVersion);
    }

    /** A rated vacancy the user moved on to {@code status}: shortlisted, prepared, applied or closed. */
    public VacancyFixture decided(VacancyStatus status) {
        rated(Band.YELLOW, 1);
        this.status = status;
        return this;
    }

    /** The agent's marks of an evaluated vacancy: hard rules the text leaves unclear and {@code other}. */
    public VacancyFixture withMarks(Mark... marks) {
        this.marks = List.of(marks);
        return this;
    }

    /** Keys of the {@link io.github.akolpako.jobscrawler.domain.evaluation.SystemFlag}s of an evaluated vacancy. */
    public VacancyFixture withFlags(String... flags) {
        this.flags = List.of(flags);
        return this;
    }

    /** The last change of the evaluation; {@link #EVALUATED_AT} unless set. */
    public VacancyFixture withEvaluatedAt(Instant evaluatedAt) {
        this.evaluatedAt = evaluatedAt;
        return this;
    }

    private VacancyFixture evaluated(
            VacancyStatus status, FilterResult filter, @Nullable Rating rating, int criteriaVersion) {
        if (text == null) {
            text = TEXT;
        }
        in(status);
        this.filter = filter;
        this.rating = rating;
        this.criteriaVersion = criteriaVersion;
        return this;
    }

    private VacancyFixture in(VacancyStatus status) {
        this.status = status;
        this.filter = null;
        this.rating = null;
        this.criteriaVersion = null;
        return this;
    }

    private Evaluation evaluation() {
        FilterResult result = filter;
        if (result == null) {
            return Evaluation.NONE;
        }
        if (result.companyBlocked()) {
            return new Evaluation.CompanyBlocked(evaluatedAt);
        }
        int version = Objects.requireNonNull(criteriaVersion, "an evaluated vacancy has a criteria version");
        Rating given = rating;
        return given == null
                ? new Evaluation.Screened(result, marks, flags, version, evaluatedAt)
                : new Evaluation.Rated(result, given, marks, flags, version, evaluatedAt);
    }

    /**
     * The status with its data: a vacancy rejected without {@link #withRejectReason} is rejected for
     * {@value RejectReason#OTHER}, one in preparation without {@link #withPreparation} started it when it was
     * discovered, without paths.
     */
    private VacancyState state() {
        return switch (status) {
            case TITLE_REJECTED -> new VacancyState.TitleRejected(titleMatch);
            case REJECTED ->
                new VacancyState.Rejected(
                        rejectReason == null ? RejectReason.OTHER : rejectReason,
                        rejectReason == null ? "Other" : rejectLabel,
                        preparation);
            case PREPARING -> new VacancyState.Preparing(startedPreparation());
            case PREPARED -> new VacancyState.Prepared(startedPreparation());
            case APPLIED -> new VacancyState.Applied(preparation);
            case CLOSED -> new VacancyState.Closed(preparation, closedReason);
            case MERGED -> new VacancyState.Merged(Objects.requireNonNull(primaryId, "merged needs a primary"));
            case DISCOVERED -> new VacancyState.Discovered(cardMark);
            case FETCHED, PASSED, FILTERED, NEW, SHORTLISTED -> VacancyState.of(status);
        };
    }

    private Preparation startedPreparation() {
        Preparation given = preparation;
        return given == null ? new Preparation(discoveredAt, null, List.of()) : given;
    }

    public Vacancy build() {
        Instant seen = lastSeenAt;
        SourceRef ref = new SourceRef(
                source,
                externalId,
                "https://www.jobs.ch/en/vacancies/detail/" + externalId + "/",
                postedAt,
                seen == null ? discoveredAt : seen,
                null,
                logoUrl);
        List<SourceRef> refs = new ArrayList<>(List.of(ref));
        refs.addAll(otherSources);
        List<StatusChange> history = new ArrayList<>();
        history.add(new StatusChange(discoveredAt, null, VacancyStatus.DISCOVERED, Actor.SYSTEM, List.of(), null));
        if (status != VacancyStatus.DISCOVERED) {
            FilterResult result = filter;
            List<String> rules = status == VacancyStatus.FILTERED && result != null ? result.ruleKeys() : List.of();
            ClosedReason reason = status == VacancyStatus.CLOSED ? closedReason : null;
            history.add(new StatusChange(discoveredAt, VacancyStatus.DISCOVERED, status, Actor.SYSTEM, rules, reason));
        }
        return Vacancy.restore(new VacancySnapshot(
                id,
                companyId,
                company,
                role,
                city,
                refs,
                text,
                attrs,
                state(),
                evaluation(),
                history,
                List.of(),
                lease,
                translation,
                launchId,
                duplicateOf,
                placeIds,
                watched,
                version));
    }
}
