package io.github.akolpako.jobscrawler.application.port.out.vacancy;

import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.domain.config.StoredTitle;
import io.github.akolpako.jobscrawler.domain.vacancy.DuplicateLink;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Stores vacancies. A source and external id pair belongs to at most one vacancy. Every write raises the vacancy's
 * version; a write of a vacancy whose version is no longer the stored one is refused.
 */
public interface VacancyRepository {

    /**
     * Stores a new vacancy and assigns its id.
     *
     * @return the stored vacancy with its id and first version
     * @throws DuplicateVacancyException when one of its sources is already stored
     * @throws IllegalArgumentException  when the vacancy already has an id
     */
    Vacancy insert(Vacancy vacancy);

    /**
     * Replaces a stored vacancy.
     *
     * @return the vacancy as stored, with its new version
     * @throws IllegalArgumentException   when the vacancy has no id or no version
     * @throws ConcurrentUpdateException  when the stored vacancy has another version or is gone
     * @throws DuplicateVacancyException  when a source it gained belongs to another vacancy
     */
    Vacancy update(Vacancy vacancy);

    Optional<Vacancy> findById(String id);

    /** The vacancies of one stored company, in every status. */
    List<Vacancy> findByCompanyId(String companyId);

    /** The vacancies merged into vacancy {@code primaryId}, see {@link Vacancy#mergedInto()}. */
    List<Vacancy> findMergedInto(String primaryId);

    /** The vacancies with these ids that are stored, in no order. */
    List<Vacancy> findByIds(Collection<String> ids);

    /** The vacancies whose {@link Vacancy#duplicateOf()} links to vacancy {@code vacancyId}. */
    List<Vacancy> findLinkedTo(String vacancyId);

    /** The vacancies whose {@link Vacancy#duplicateOf()} is of {@code kind}. */
    List<Vacancy> findDuplicates(DuplicateLink.Kind kind);

    List<Vacancy> findByStatus(VacancyStatus status);

    /** The {@code rejected} vacancies with a rejection after {@code since}, in no particular order. */
    List<Vacancy> findRejectedSince(Instant since);

    long countByStatus(VacancyStatus status);

    /**
     * How many vacancies in {@code status} each source knows, by source id; sources without any are left out. A vacancy
     * with several postings of one source counts once.
     */
    Map<String, Long> countBySource(VacancyStatus status);

    /** The {@link VacancyStatus#TITLE_REJECTED} vacancies, without their texts and history. */
    List<TitleRejection> findTitleRejections();

    /**
     * The title of every stored vacancy but the {@link VacancyStatus#MERGED} ones, in any other status, with what became
     * of it; read without texts and history. A merged posting is left out: its vacancy counts once.
     */
    List<StoredTitle> findTitles();

    /**
     * The first {@code limit} of the waiting vacancies, freshest first: by the earliest publication date of their
     * sources, latest first, a vacancy without a date after those with one; then by discovery, latest first; then by
     * id, last first.
     */
    List<Vacancy> findWaiting(Waiting waiting, int limit);

    /** The waiting vacancies of the companies {@code companyIds}, in the order of {@link #findWaiting}. */
    List<Vacancy> findWaitingOfCompanies(Waiting waiting, Collection<String> companyIds);

    /** The waiting vacancies evaluated with other criteria than {@link Waiting#criteriaVersion()}, or with none. */
    List<Vacancy> findWaitingScreenedWithOther(Waiting waiting);

    /** Whether a waiting vacancy was evaluated with {@link Waiting#criteriaVersion()}. */
    boolean anyWaitingScreenedWithSame(Waiting waiting);

    /** How many vacancies of the queue a live lease holds. */
    long countLeased(Waiting waiting);

    /**
     * Whether a vacancy in {@code queue} carries a lease of that queue that ran out by {@code now} and after
     * {@code since}, whatever its criteria version.
     */
    boolean anyLeaseRanOut(VacancyStatus queue, Instant since, Instant now);

    /** The vacancies in one of {@code statuses} evaluated with criteria older than {@code version}. */
    List<EvaluatedVacancy> findEvaluatedBefore(Collection<VacancyStatus> statuses, int version);

    /** The ids of vacancies in any status whose rating has no score and is not in the legacy watch group. */
    List<String> findUnscoredIds();

    /** The vacancies that name their employer but are linked to no company. */
    List<Vacancy> findWithoutCompany();

    /** The vacancies carrying the lease of batch {@code batchId}, whether it ran out or not. */
    List<Vacancy> findByLeaseBatchId(String batchId);

    /** Returns those of {@code externalIds} that a stored vacancy of {@code source} already has. */
    Set<String> findKnownExternalIds(String source, Collection<String> externalIds);

    /**
     * The vacancies closed as {@link io.github.akolpako.jobscrawler.domain.vacancy.ClosedReason#UNSEEN} that have a
     * posting of {@code source} with one of {@code externalIds}.
     */
    List<Vacancy> findClosedUnseen(String source, Collection<String> externalIds);

    /**
     * Sets {@link io.github.akolpako.jobscrawler.domain.vacancy.SourceRef#lastSeenAt()} of the stored source references
     * of {@code source} with one of {@code externalIds}; a reference taken down is not any more. Unknown ids are
     * ignored. Raises the version of every
     * vacancy it changes, so a whole write of an older copy cannot undo it.
     */
    void markSeen(String source, Collection<String> externalIds, Instant seenAt);

    /**
     * Gives the stored source references of {@code source} the logo the site showed with them, by external id; a
     * reference with a logo keeps it and unknown ids are ignored. Raises the version of every vacancy it changes, so
     * a whole write of an older copy cannot undo it.
     */
    void addLogoLinks(String source, Map<String, String> logoByExternalId);

    /**
     * Gives a vacancy whose first source reference is of {@code source} with one of the external ids the title the
     * site gives it now, by external id, when the stored title is that title with an ending after a dash between
     * spaces ({@code Software Engineer - Solothurn} for {@code Software Engineer}); any other title stays, unknown
     * ids are ignored. Raises the version of every vacancy it changes, so a whole write of an older copy cannot undo
     * it.
     */
    void shortenRoles(String source, Map<String, String> roleByExternalId);

    /**
     * The logo a site showed with a posting of each of {@code companyIds}: of the posting seen last among those with
     * one, any status. Companies none of whose postings showed a logo are left out.
     */
    Map<String, String> findLogoLinks(Collection<String> companyIds);

    /**
     * Those of {@code companyIds} with a vacancy whose text was taken, whatever became of it since: the company a
     * text was taken of last comes first.
     */
    List<String> findCompaniesWithText(Collection<String> companyIds);

    /**
     * Sets {@link Vacancy#placeIds()} of every vacancy whose city has the key {@code placeKey}. Raises the version of
     * every vacancy it changes, so a whole write of an older copy cannot undo it.
     */
    void locate(String placeKey, List<String> placeIds);

    /** Takes the places from every vacancy whose city has a key of {@code placeKeys}, as {@link #locate} sets them. */
    void clearPlaces(Collection<String> placeKeys);

    /** How many vacancies, in any status, stand in each place: by place id, places without vacancies left out. */
    Map<String, Long> countByPlace();

    /** How many vacancies, in any status, have a city of each of {@code placeKeys}; keys without vacancies left out. */
    Map<String, Long> countByPlaceKeys(Collection<String> placeKeys);

    /** One vacancy whose city has the key {@code placeKey}, the latest stored. */
    Optional<Vacancy> findLatestByPlaceKey(String placeKey);

    /**
     * How many vacancies compared for duplicates have a city of each of {@code placeKeys}; keys without such
     * vacancies left out. Compared are all but those {@link VacancyStatus#TITLE_REJECTED} and those
     * {@linkplain Vacancy#companyBlocked() filtered out for a blocked company}: those need no place.
     */
    Map<String, Long> countComparedByPlaceKeys(Collection<String> placeKeys);

    /**
     * The latest stored vacancy compared for duplicates, as {@link #countComparedByPlaceKeys} counts them, with a city
     * of {@code placeKey}.
     */
    Optional<Vacancy> findLatestComparedByPlaceKey(String placeKey);

    /** The distinct cities of the stored vacancies, as the sites wrote them. */
    List<String> findCities();
}
