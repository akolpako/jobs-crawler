package io.github.akolpako.jobscrawler.adapter.out.mongo;

import io.github.akolpako.jobscrawler.domain.evaluation.Criteria;
import io.github.akolpako.jobscrawler.domain.evaluation.Evaluation;
import io.github.akolpako.jobscrawler.domain.evaluation.FilterResult;
import io.github.akolpako.jobscrawler.domain.evaluation.Finding;
import io.github.akolpako.jobscrawler.domain.evaluation.MinusQuote;
import io.github.akolpako.jobscrawler.domain.evaluation.Rating;
import io.github.akolpako.jobscrawler.domain.evaluation.RuleBreach;
import io.github.akolpako.jobscrawler.domain.evaluation.Score;
import io.github.akolpako.jobscrawler.domain.place.PlaceKey;
import io.github.akolpako.jobscrawler.domain.shared.Actor;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import io.github.akolpako.jobscrawler.domain.vacancy.Attrs;
import io.github.akolpako.jobscrawler.domain.vacancy.CardAdvice;
import io.github.akolpako.jobscrawler.domain.vacancy.CardMark;
import io.github.akolpako.jobscrawler.domain.vacancy.ClosedReason;
import io.github.akolpako.jobscrawler.domain.vacancy.CvCheck;
import io.github.akolpako.jobscrawler.domain.vacancy.DecisionNote;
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
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * The fields of the evaluation are absent in documents stored before it existed: {@code marks} and {@code flags}
 * then read as empty, the others as {@code null}.
 *
 * @param marks       the agent's marks, absent when there are none
 * @param flags       keys of system flags; absent when there are none
 * @param rejectLabel the label of {@code rejectReason}; absent unless rejected, and in documents rejected before labels
 * @param decisions the user's notes; absent in older documents, read as empty
 * @param lease       absent unless the vacancy was leased and the lease was not released
 * @param titleMatch  absent unless the vacancy is {@code title_rejected} by a fail word; older documents
 *                    get it from the next collection
 * @param preparation absent until the vacancy was {@code preparing}
 * @param translation absent until the agent translated the text
 * @param launchId    the start of the collector that found it; absent in documents stored before launches existed
 * @param duplicateOf the vacancy it may repeat; absent when there is none, and in documents stored before links
 * @param placeKey    the key of the city, which finds the vacancies of one spelling; absent without a city, and in
 *                    documents stored before places until the startup sets it
 * @param placeIds    the places of the city; absent in documents stored before places, read as empty
 * @param watched     {@code true} when the user put the vacancy on the watch list; absent otherwise
 * @param mergedInto  the primary of a {@code merged} vacancy; absent in any other status
 * @param closedReason why a {@code closed} vacancy closed; absent in any other status, and in documents closed before
 *                     reasons, which read as {@code taken_down}
 * @param card      what is known about the card of a {@code discovered} vacancy; absent in any other status, for a card
 *                  not judged, and in documents stored before the card check
 * @param version   the optimistic lock version; {@code null} only in a document stored before versioning, until
 *                  the startup sets it to 0
 */
@Document(VacancyDocument.COLLECTION)
public record VacancyDocument(
        @Id String id,
        @Nullable String company,
        @Nullable String companyId,
        String role,
        @Nullable String city,
        List<SourceRefDocument> sources,
        @Nullable String text,
        AttrsDocument attrs,
        String status,
        @Nullable FilterDocument filter,
        @Nullable RatingDocument rating,
        @Nullable List<MarkDocument> marks,
        @Nullable List<String> flags,
        @Nullable Integer criteriaVersion,
        @Nullable Instant evaluatedAt,
        @Nullable String rejectReason,
        @Nullable String rejectLabel,
        List<StatusChangeDocument> history,
        @Nullable List<DecisionNoteDocument> decisions,
        @Nullable LeaseDocument lease,
        @Nullable String titleMatch,
        @Nullable PreparationDocument preparation,
        @Nullable TranslationDocument translation,
        @Nullable String launchId,
        @Nullable DuplicateLinkDocument duplicateOf,
        @Nullable String placeKey,
        @Nullable List<String> placeIds,
        @Nullable Boolean watched,
        @Nullable String mergedInto,
        @Nullable String closedReason,
        @Nullable CardDocument card,
        @Version @Nullable Long version) {

    public static final String COLLECTION = "vacancies";
    public static final String PLACE_KEY = "placeKey";
    public static final String PLACE_IDS = "placeIds";
    public static final String WATCHED = "watched";
    /** The key of a rule that filtered the vacancy out, matched against each of its rules. */
    public static final String FILTER_RULE = "filter.rules.criterion";

    public static final String MERGED_INTO = "mergedInto";
    public static final String CLOSED_REASON = "closedReason";

    public static VacancyDocument from(Vacancy vacancy, String id) {
        Evaluation evaluation = vacancy.evaluation();
        FilterResult filter = evaluation.findFilter().orElse(null);
        Rating rating = evaluation.findRating().orElse(null);
        Lease lease = vacancy.lease();
        Preparation preparation = vacancy.preparation().orElse(null);
        VacancyState.Rejected rejection = vacancy.rejection().orElse(null);
        Translation translation = vacancy.translation();
        DuplicateLink duplicateOf = vacancy.duplicateOf();
        return new VacancyDocument(
                id,
                vacancy.company(),
                vacancy.companyId(),
                vacancy.role(),
                vacancy.city(),
                vacancy.sources().stream().map(SourceRefDocument::from).toList(),
                vacancy.text(),
                AttrsDocument.from(vacancy.attrs()),
                Keys.of(vacancy.status()),
                filter == null ? null : FilterDocument.from(filter),
                rating == null ? null : RatingDocument.from(rating),
                evaluation.marks().stream().map(MarkDocument::from).toList(),
                evaluation.flags(),
                evaluation.findCriteriaVersion().orElse(null),
                evaluation.findEvaluatedAt().orElse(null),
                rejection == null ? null : rejection.reason(),
                rejection == null ? null : rejection.label(),
                vacancy.history().stream().map(StatusChangeDocument::from).toList(),
                vacancy.decisions().stream().map(DecisionNoteDocument::from).toList(),
                lease == null ? null : LeaseDocument.from(lease),
                vacancy.titleMatch().orElse(null),
                preparation == null ? null : PreparationDocument.from(preparation),
                translation == null ? null : TranslationDocument.from(translation),
                vacancy.launchId(),
                duplicateOf == null ? null : DuplicateLinkDocument.from(duplicateOf),
                PlaceKey.of(vacancy.city()).orElse(null),
                vacancy.placeIds(),
                vacancy.watched() ? Boolean.TRUE : null,
                vacancy.mergedInto().orElse(null),
                vacancy.closedReason().map(Keys::of).orElse(null),
                vacancy.cardMark().map(CardDocument::from).orElse(null),
                vacancy.version());
    }

    public Vacancy toDomain() {
        LeaseDocument storedLease = lease;
        List<DecisionNoteDocument> storedDecisions = decisions;
        TranslationDocument storedTranslation = translation;
        DuplicateLinkDocument storedLink = duplicateOf;
        List<String> storedPlaceIds = placeIds;
        return Vacancy.restore(new VacancySnapshot(
                id,
                companyId,
                company,
                role,
                city,
                sources.stream().map(SourceRefDocument::toDomain).toList(),
                text,
                attrs.toDomain(),
                state(),
                evaluation(),
                history.stream().map(StatusChangeDocument::toDomain).toList(),
                storedDecisions == null
                        ? List.of()
                        : storedDecisions.stream()
                                .map(DecisionNoteDocument::toDomain)
                                .toList(),
                storedLease == null ? null : storedLease.toDomain(),
                storedTranslation == null ? null : storedTranslation.toDomain(),
                launchId,
                storedLink == null ? null : storedLink.toDomain(),
                storedPlaceIds == null ? List.of() : storedPlaceIds,
                Boolean.TRUE.equals(watched),
                version));
    }

    /**
     * The evaluation by the stage it reached: no filter is no evaluation, a blocked company's filter has no criteria
     * version, a rating comes after the hard rules.
     */
    private Evaluation evaluation() {
        FilterDocument storedFilter = filter;
        RatingDocument storedRating = rating;
        Integer storedVersion = criteriaVersion;
        Instant storedAt = evaluatedAt;
        if (storedFilter == null) {
            if (storedRating != null) {
                throw new IllegalArgumentException("Vacancy " + id + " has a rating without a filter");
            }
            return Evaluation.NONE;
        }
        FilterResult result = storedFilter.toDomain();
        Instant at = Objects.requireNonNull(storedAt, () -> "Vacancy " + id + " has a filter without evaluatedAt");
        if (result.companyBlocked()) {
            return new Evaluation.CompanyBlocked(at);
        }
        int version =
                Objects.requireNonNull(storedVersion, () -> "Vacancy " + id + " has a filter without criteriaVersion");
        List<MarkDocument> storedMarks = marks;
        List<String> storedFlags = flags;
        List<Criteria.Mark> agentMarks = storedMarks == null
                ? List.of()
                : storedMarks.stream().map(MarkDocument::toDomain).toList();
        List<String> systemFlags = storedFlags == null ? List.of() : storedFlags;
        return storedRating == null
                ? new Evaluation.Screened(result, agentMarks, systemFlags, version, at)
                : new Evaluation.Rated(result, storedRating.toDomain(), agentMarks, systemFlags, version, at);
    }

    /** The status with its data; fields another status would have are not read. */
    private VacancyState state() {
        VacancyStatus parsed = Keys.parse(VacancyStatus.class, status);
        PreparationDocument storedPreparation = preparation;
        Preparation prepared = storedPreparation == null ? null : storedPreparation.toDomain();
        return switch (parsed) {
            case TITLE_REJECTED -> new VacancyState.TitleRejected(titleMatch);
            case REJECTED ->
                new VacancyState.Rejected(
                        Objects.requireNonNull(rejectReason, () -> "Rejected vacancy " + id + " has no rejectReason"),
                        rejectLabel,
                        prepared);
            case PREPARING -> new VacancyState.Preparing(requirePreparation(prepared));
            case PREPARED -> new VacancyState.Prepared(requirePreparation(prepared));
            case APPLIED -> new VacancyState.Applied(prepared);
            case CLOSED ->
                new VacancyState.Closed(
                        prepared,
                        closedReason == null ? ClosedReason.TAKEN_DOWN : Keys.parse(ClosedReason.class, closedReason));
            case MERGED ->
                new VacancyState.Merged(
                        Objects.requireNonNull(mergedInto, () -> "Merged vacancy " + id + " has no mergedInto"));
            case DISCOVERED -> new VacancyState.Discovered(card == null ? null : card.toDomain());
            case FETCHED, PASSED, FILTERED, NEW, SHORTLISTED -> VacancyState.of(parsed);
        };
    }

    private Preparation requirePreparation(@Nullable Preparation prepared) {
        return Objects.requireNonNull(prepared, () -> "Vacancy " + id + " is " + status + " without a preparation");
    }

    /** @param text absent unless the mark is {@code other} */
    public record MarkDocument(String key, @Nullable String text) {

        static MarkDocument from(Criteria.Mark mark) {
            return new MarkDocument(mark.key(), mark.text());
        }

        public Criteria.Mark toDomain() {
            return new Criteria.Mark(key, text);
        }
    }

    /**
     * @param advice          {@code download}, {@code later}, or {@code user} for a vacancy the user returned
     * @param criteriaVersion absent for {@code user}
     */
    record CardDocument(String advice, @Nullable Integer criteriaVersion, Instant at) {

        private static final String USER = "user";

        static CardDocument from(CardMark mark) {
            return switch (mark) {
                case CardMark.Judged judged ->
                    new CardDocument(Keys.of(judged.advice()), judged.criteriaVersion(), judged.at());
                case CardMark.UserReturned returned -> new CardDocument(USER, null, returned.at());
            };
        }

        CardMark toDomain() {
            if (USER.equals(advice)) {
                return new CardMark.UserReturned(at);
            }
            return new CardMark.Judged(
                    Keys.parse(CardAdvice.class, advice),
                    Objects.requireNonNull(criteriaVersion, "a judged card without criteriaVersion"),
                    at);
        }
    }

    /** @param cvCheck absent until the skill records a check, and in documents written before it could */
    record PreparationDocument(
            Instant startedAt,
            @Nullable String notePath,
            List<FileDocument> files,
            @Nullable CvCheckDocument cvCheck) {

        static PreparationDocument from(Preparation preparation) {
            CvCheck check = preparation.cvCheck();
            return new PreparationDocument(
                    preparation.startedAt(),
                    preparation.notePath(),
                    preparation.files().stream().map(FileDocument::from).toList(),
                    check == null ? null : CvCheckDocument.from(check));
        }

        public Preparation toDomain() {
            CvCheckDocument check = cvCheck;
            return new Preparation(
                    startedAt,
                    notePath,
                    files.stream().map(FileDocument::toDomain).toList(),
                    check == null ? null : check.toDomain());
        }
    }

    /**
     * @param targetLanguage absent in documents written before translations into other languages, read as
     *                       {@link MainLanguage#EN}: all of them were English
     * @param text           absent when the original is in the target language
     */
    record TranslationDocument(
            String sourceLanguage,
            @Nullable String targetLanguage,
            @Nullable String text,
            Instant at) {

        static TranslationDocument from(Translation translation) {
            return new TranslationDocument(
                    translation.sourceLanguage(),
                    translation.targetLanguage().key(),
                    translation.text(),
                    translation.at());
        }

        // A document the domain refuses is a fault of the store, not of a client.
        public Translation toDomain() {
            String storedTarget = targetLanguage;
            try {
                return new Translation(
                        sourceLanguage,
                        storedTarget == null ? MainLanguage.EN : MainLanguage.of(storedTarget),
                        text,
                        at);
            } catch (InvalidValueException e) {
                throw new IllegalStateException("A stored translation is broken: " + e.getMessage(), e);
            }
        }
    }

    /** {@code kind} is {@code cv}, {@code letter} or {@code other}. */
    record FileDocument(String kind, String path) {

        static FileDocument from(FileRef file) {
            return new FileDocument(Keys.of(file.kind()), file.path());
        }

        public FileRef toDomain() {
            return new FileRef(Keys.parse(FileRef.Kind.class, kind), path);
        }
    }

    /** {@code queue} is the status key the vacancy waited in. */
    record LeaseDocument(String batchId, String queue, int criteriaVersion, Instant expiresAt) {

        static LeaseDocument from(Lease lease) {
            return new LeaseDocument(
                    lease.batchId(), Keys.of(lease.queue()), lease.criteriaVersion(), lease.expiresAt());
        }

        public Lease toDomain() {
            return new Lease(batchId, Keys.parse(VacancyStatus.class, queue), criteriaVersion, expiresAt);
        }
    }

    /**
     * {@code verdict} is {@code pass} or {@code reject}.
     *
     * @param step {@code card}, {@code filter} or {@code rating}; {@code null} in older documents, which only the
     *             filter step judged
     */
    public record FilterDocument(
            String verdict,
            @Nullable List<RuleDocument> rules,
            @Nullable List<RuleDocument> unconfirmed,
            @Nullable String step) {

        static FilterDocument from(FilterResult filter) {
            return new FilterDocument(
                    Keys.of(filter.verdict()),
                    RuleDocument.listOf(filter.rules()),
                    RuleDocument.listOf(filter.unconfirmed()),
                    Keys.of(filter.step()));
        }

        /** A filter read as a raw document, for queries that project only some fields. */
        public static FilterDocument read(org.bson.Document filter) {
            return new FilterDocument(
                    Objects.requireNonNull(filter.getString("verdict"), "filter.verdict"),
                    RuleDocument.read(filter.getList("rules", org.bson.Document.class)),
                    RuleDocument.read(filter.getList("unconfirmed", org.bson.Document.class)),
                    filter.getString("step"));
        }

        public FilterResult toDomain() {
            String stored = step;
            return new FilterResult(
                    Keys.parse(FilterResult.Verdict.class, verdict),
                    RuleDocument.toDomain(rules),
                    RuleDocument.toDomain(unconfirmed),
                    stored == null ? FilterResult.Step.FILTER : Keys.parse(FilterResult.Step.class, stored));
        }
    }

    /**
     * @param quote absent for a blocked company and for a rule the agent gave no quote for
     * @param found absent when the rater gave none, and in documents stored before it was asked for
     */
    public record RuleDocument(
            String criterion,
            @Nullable String quote,
            @Nullable String found) {

        /** {@code null} for no rules: an empty list is not written. */
        static @Nullable List<RuleDocument> listOf(List<RuleBreach> rules) {
            return rules.isEmpty()
                    ? null
                    : rules.stream()
                            .map(rule -> new RuleDocument(rule.criterion(), rule.quote(), rule.found()))
                            .toList();
        }

        static @Nullable List<RuleDocument> read(@Nullable List<org.bson.Document> stored) {
            return stored == null
                    ? null
                    : stored.stream()
                            .map(rule -> new RuleDocument(
                                    Objects.requireNonNull(
                                            rule.getString("criterion"), "filter rule without criterion"),
                                    rule.getString("quote"),
                                    rule.getString("found")))
                            .toList();
        }

        public static List<RuleBreach> toDomain(@Nullable List<RuleDocument> stored) {
            return stored == null
                    ? List.of()
                    : stored.stream()
                            .map(rule -> new RuleBreach(rule.criterion(), rule.quote(), rule.found()))
                            .toList();
        }
    }

    /**
     * @param group        the band key, a group of the criteria before scores, or {@code watch} of a watched company's
     *                     vacancy that an older server did not rate
     * @param raw          the sum of the weights; {@code null} together with {@code score}
     * @param score        the score from 0 to 100; {@code null} in the {@code watch} group and in documents written
     *                     before scores, which a schema step scores
     * @param minusQuotes  quotes of minuses found in the text; {@code null} in documents written before minus quotes
     * @param missedQuotes quotes of minuses not in the text; {@code null} in documents written before minus quotes
     * @param plusFound    what the text shows for the pluses; {@code null} in documents written before findings
     * @param minusFound   what the text shows for the minuses; {@code null} in documents written before findings
     */
    public record RatingDocument(
            String group,
            List<Integer> plus,
            List<Integer> minus,
            String summary,
            @Nullable Integer raw,
            @Nullable Integer score,
            @Nullable List<MinusQuoteDocument> minusQuotes,
            @Nullable List<MinusQuoteDocument> missedQuotes,
            @Nullable List<FindingDocument> plusFound,
            @Nullable List<FindingDocument> minusFound) {

        static RatingDocument from(Rating rating) {
            Score scored = rating.score();
            return new RatingDocument(
                    rating.group(),
                    rating.plus(),
                    rating.minus(),
                    rating.summary(),
                    scored == null ? null : scored.raw(),
                    scored == null ? null : scored.value(),
                    MinusQuoteDocument.from(rating.minusQuotes()),
                    MinusQuoteDocument.from(rating.missedQuotes()),
                    FindingDocument.from(rating.plusFound()),
                    FindingDocument.from(rating.minusFound()));
        }

        public Rating toDomain() {
            Integer storedRaw = raw;
            Integer storedScore = score;
            return new Rating(
                    group,
                    plus,
                    minus,
                    summary,
                    storedRaw == null || storedScore == null ? null : new Score(storedRaw, storedScore),
                    MinusQuoteDocument.toDomain(minusQuotes),
                    MinusQuoteDocument.toDomain(missedQuotes),
                    FindingDocument.toDomain(plusFound),
                    FindingDocument.toDomain(minusFound));
        }
    }

    record FindingDocument(int n, String words) {

        static List<FindingDocument> from(List<Finding> findings) {
            return findings.stream()
                    .map(found -> new FindingDocument(found.n(), found.words()))
                    .toList();
        }

        public static List<Finding> toDomain(@Nullable List<FindingDocument> stored) {
            return stored == null
                    ? List.of()
                    : stored.stream()
                            .map(found -> new Finding(found.n(), found.words()))
                            .toList();
        }
    }

    record MinusQuoteDocument(int n, String quote) {

        static List<MinusQuoteDocument> from(List<MinusQuote> quotes) {
            return quotes.stream()
                    .map(quote -> new MinusQuoteDocument(quote.n(), quote.quote()))
                    .toList();
        }

        public static List<MinusQuote> toDomain(@Nullable List<MinusQuoteDocument> stored) {
            return stored == null
                    ? List.of()
                    : stored.stream()
                            .map(quote -> new MinusQuote(quote.n(), quote.quote()))
                            .toList();
        }
    }

    /**
     * {@code postedAt} is an ISO date string: a BSON date would carry a time and a zone the source never gave.
     *
     * @param goneAt  absent while the site has the posting, and in documents stored before it was recorded
     * @param logoUrl absent when the site showed no logo, and in documents stored before it was read
     */
    public record SourceRefDocument(
            String source,
            String externalId,
            String url,
            @Nullable String postedAt,
            Instant lastSeenAt,
            @Nullable Instant goneAt,
            @Nullable String logoUrl) {

        static SourceRefDocument from(SourceRef ref) {
            LocalDate date = ref.postedAt();
            String postedAt = date == null ? null : date.toString();
            return new SourceRefDocument(
                    ref.source(), ref.externalId(), ref.url(), postedAt, ref.lastSeenAt(), ref.goneAt(), ref.logoUrl());
        }

        public SourceRef toDomain() {
            LocalDate date = postedAt == null ? null : LocalDate.parse(postedAt);
            return new SourceRef(source, externalId, url, date, lastSeenAt, goneAt, logoUrl);
        }
    }

    /** {@code kind} is {@code doubtful}, {@code parallel} or {@code reposted}. */
    record DuplicateLinkDocument(String vacancyId, double similarity, String kind) {

        static DuplicateLinkDocument from(DuplicateLink link) {
            return new DuplicateLinkDocument(link.vacancyId(), link.similarity(), Keys.of(link.kind()));
        }

        DuplicateLink toDomain() {
            return new DuplicateLink(vacancyId, similarity, Keys.parse(DuplicateLink.Kind.class, kind));
        }
    }

    public record AttrsDocument(
            @Nullable Integer salaryFrom,
            @Nullable Integer salaryTo,
            @Nullable String currency,
            @Nullable String language,
            @Nullable String workplace,
            @Nullable String employmentType) {

        private static final String LEGACY_CURRENCY = "CHF";

        static AttrsDocument from(Attrs attrs) {
            return new AttrsDocument(
                    attrs.salaryFrom(),
                    attrs.salaryTo(),
                    attrs.currency(),
                    attrs.language(),
                    attrs.workplace(),
                    attrs.employmentType());
        }

        /** A salary stored without a currency is in francs: only swissdevjobs gave a salary before currencies. */
        public Attrs toDomain() {
            boolean salary = salaryFrom != null || salaryTo != null;
            if (!salary && currency != null) {
                throw new IllegalStateException("Stored attrs have a currency " + currency + " without a salary");
            }
            String stored = currency;
            String inCurrency = salary && stored == null ? LEGACY_CURRENCY : stored;
            return new Attrs(salaryFrom, salaryTo, inCurrency, language, workplace, employmentType);
        }
    }

    /** @param rules the keys of the rules of a move to {@code filtered}; absent on other moves and older entries */
    record StatusChangeDocument(
            Instant at,
            @Nullable String from,
            String to,
            String by,
            @Nullable List<String> rules,
            @Nullable String closedReason) {

        static StatusChangeDocument from(StatusChange change) {
            return new StatusChangeDocument(
                    change.at(),
                    Keys.ofNullable(change.from()),
                    Keys.of(change.to()),
                    Keys.of(change.by()),
                    change.rules().isEmpty() ? null : change.rules(),
                    Keys.ofNullable(change.closedReason()));
        }

        StatusChange toDomain() {
            List<String> stored = rules;
            return new StatusChange(
                    at,
                    Keys.parseNullable(VacancyStatus.class, from),
                    Keys.parse(VacancyStatus.class, to),
                    Keys.parse(Actor.class, by),
                    stored == null ? List.of() : stored,
                    Keys.parseNullable(ClosedReason.class, closedReason));
        }
    }

    record DecisionNoteDocument(Instant at, String text) {

        static DecisionNoteDocument from(DecisionNote note) {
            return new DecisionNoteDocument(note.at(), note.text());
        }

        DecisionNote toDomain() {
            return new DecisionNote(at, text);
        }
    }
}
