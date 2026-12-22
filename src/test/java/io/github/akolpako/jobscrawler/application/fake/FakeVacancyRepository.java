package io.github.akolpako.jobscrawler.application.fake;

import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.application.port.out.shared.StoreRefusal;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.DuplicateVacancyException;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.EvaluatedVacancy;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.OtherMark;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.TitleRejection;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyRepository;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyTrace;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyTraces;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.Waiting;
import io.github.akolpako.jobscrawler.domain.config.StoredTitle;
import io.github.akolpako.jobscrawler.domain.config.TitleOutcome;
import io.github.akolpako.jobscrawler.domain.evaluation.FilterResult;
import io.github.akolpako.jobscrawler.domain.evaluation.Rating;
import io.github.akolpako.jobscrawler.domain.place.PlaceKey;
import io.github.akolpako.jobscrawler.domain.vacancy.ClosedReason;
import io.github.akolpako.jobscrawler.domain.vacancy.DuplicateLink;
import io.github.akolpako.jobscrawler.domain.vacancy.SourceRef;
import io.github.akolpako.jobscrawler.domain.vacancy.StatusChange;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancySnapshot;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.time.Instant;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Thread-safe, so tests can run use cases in parallel over it. */
public final class FakeVacancyRepository implements VacancyRepository, VacancyTraces {

    private static final Pattern ENDING = Pattern.compile("\\s+[-\u2013]\\s+\\S");

    private static final Comparator<Vacancy> FRESHEST_FIRST = Comparator.comparing(
                    Vacancy::postedAt, Comparator.nullsLast(Comparator.reverseOrder()))
            .thenComparing(Vacancy::discoveredAt, Comparator.reverseOrder())
            .thenComparing(vacancy -> Objects.requireNonNull(vacancy.id()), Comparator.reverseOrder());

    private final Map<String, Vacancy> vacancies = new LinkedHashMap<>();
    private int nextId = 1;

    @Override
    public synchronized Vacancy insert(Vacancy vacancy) {
        if (vacancy.id() != null) {
            throw new IllegalArgumentException("Vacancy " + vacancy.id() + " is already stored");
        }
        if (vacancy.version() != null) {
            throw new IllegalArgumentException("A new vacancy has no version");
        }
        requireSourcesFree(vacancy, null);
        String id = "v" + nextId++;
        Vacancy stored = copy(vacancy, id, vacancy.sources(), 0L);
        vacancies.put(id, stored);
        return copy(stored);
    }

    @Override
    public synchronized Vacancy update(Vacancy vacancy) {
        String id = vacancy.id();
        if (id == null) {
            throw new IllegalArgumentException("Vacancy is not stored yet");
        }
        Long version = vacancy.version();
        if (version == null) {
            throw new IllegalArgumentException("Vacancy " + id + " has no version");
        }
        Vacancy current = vacancies.get(id);
        if (current == null || !version.equals(current.version())) {
            throw new ConcurrentUpdateException(StoreRefusal.VACANCY_CHANGED.with(id));
        }
        requireSourcesFree(vacancy, id);
        Vacancy stored = copy(vacancy, id, vacancy.sources(), version + 1);
        vacancies.put(id, stored);
        return copy(stored);
    }

    @Override
    public synchronized List<Vacancy> findByCompanyId(String companyId) {
        return select(vacancy -> companyId.equals(vacancy.companyId()));
    }

    @Override
    public synchronized List<Vacancy> findMergedInto(String primaryId) {
        return select(vacancy -> vacancy.mergedInto().filter(primaryId::equals).isPresent());
    }

    @Override
    public synchronized List<Vacancy> findByIds(Collection<String> ids) {
        return select(vacancy -> ids.contains(vacancy.id()));
    }

    @Override
    public synchronized List<Vacancy> findLinkedTo(String vacancyId) {
        return select(vacancy -> vacancy.duplicateOf() != null
                && Objects.requireNonNull(vacancy.duplicateOf()).vacancyId().equals(vacancyId));
    }

    @Override
    public synchronized List<Vacancy> findDuplicates(DuplicateLink.Kind kind) {
        return select(vacancy -> vacancy.duplicateOf() != null
                && Objects.requireNonNull(vacancy.duplicateOf()).kind() == kind);
    }

    private List<Vacancy> select(Predicate<Vacancy> wanted) {
        return vacancies.values().stream()
                .filter(wanted)
                .map(FakeVacancyRepository::copy)
                .toList();
    }

    @Override
    public synchronized Optional<Vacancy> findById(String id) {
        return Optional.ofNullable(vacancies.get(id)).map(FakeVacancyRepository::copy);
    }

    /** @return the stored vacancy {@code id}; throws when there is none */
    public Vacancy get(String id) {
        return findById(id).orElseThrow(() -> new IllegalStateException("Vacancy " + id + " is not stored"));
    }

    /** @return the vacancy as it is stored now; throws when it is gone */
    public Vacancy get(Vacancy vacancy) {
        return get(Objects.requireNonNull(vacancy.id(), "Vacancy is not stored yet"));
    }

    @Override
    public synchronized List<Vacancy> findByStatus(VacancyStatus status) {
        return vacancies.values().stream()
                .filter(vacancy -> vacancy.status() == status)
                .map(FakeVacancyRepository::copy)
                .toList();
    }

    @Override
    public synchronized List<Vacancy> findRejectedSince(Instant since) {
        return vacancies.values().stream()
                .filter(vacancy -> vacancy.status() == VacancyStatus.REJECTED)
                .filter(vacancy -> vacancy.history().stream()
                        .anyMatch(change -> change.to() == VacancyStatus.REJECTED
                                && change.at().isAfter(since)))
                .map(FakeVacancyRepository::copy)
                .toList();
    }

    @Override
    public synchronized long countByStatus(VacancyStatus status) {
        return vacancies.values().stream()
                .filter(vacancy -> vacancy.status() == status)
                .count();
    }

    @Override
    public synchronized List<TitleRejection> findTitleRejections() {
        return vacancies.values().stream()
                .filter(vacancy -> vacancy.status() == VacancyStatus.TITLE_REJECTED)
                .map(vacancy -> new TitleRejection(
                        Objects.requireNonNull(vacancy.id()),
                        vacancy.role(),
                        vacancy.titleMatch().orElse(null)))
                .toList();
    }

    @Override
    public synchronized List<StoredTitle> findTitles() {
        return vacancies.values().stream()
                .filter(vacancy -> vacancy.status() != VacancyStatus.MERGED)
                .map(vacancy -> new StoredTitle(
                        Objects.requireNonNull(vacancy.id()),
                        vacancy.role(),
                        TitleOutcome.of(
                                vacancy.evaluation()
                                        .findRating()
                                        .map(Rating::group)
                                        .orElse(null),
                                vacancy.evaluation().findFilter().orElse(null))))
                .toList();
    }

    @Override
    public synchronized List<Vacancy> findWaiting(Waiting waiting, int limit) {
        if (limit < 1) {
            throw new IllegalArgumentException("A limit of " + limit + " finds nothing");
        }
        return waiting(waiting, vacancy -> true).limit(limit).toList();
    }

    @Override
    public synchronized List<Vacancy> findWaitingOfCompanies(Waiting waiting, Collection<String> companyIds) {
        return waiting(waiting, vacancy -> vacancy.companyId() != null && companyIds.contains(vacancy.companyId()))
                .toList();
    }

    @Override
    public synchronized List<Vacancy> findWaitingScreenedWithOther(Waiting waiting) {
        return waiting(waiting, vacancy -> !screenedWith(vacancy, waiting.criteriaVersion()))
                .toList();
    }

    @Override
    public synchronized boolean anyWaitingScreenedWithSame(Waiting waiting) {
        return waiting(waiting, vacancy -> screenedWith(vacancy, waiting.criteriaVersion()))
                .findAny()
                .isPresent();
    }

    @Override
    public synchronized long countLeased(Waiting waiting) {
        return vacancies.values().stream()
                .filter(vacancy ->
                        vacancy.status() == waiting.queue() && vacancy.leased(waiting.now(), waiting.criteriaVersion()))
                .count();
    }

    @Override
    public synchronized boolean anyLeaseRanOut(VacancyStatus queue, Instant since, Instant now) {
        return vacancies.values().stream()
                .filter(vacancy -> vacancy.status() == queue)
                .map(Vacancy::lease)
                .filter(Objects::nonNull)
                .anyMatch(lease -> lease.queue() == queue
                        && !lease.unexpired(now)
                        && lease.expiresAt().isAfter(since));
    }

    @Override
    public synchronized List<EvaluatedVacancy> findEvaluatedBefore(Collection<VacancyStatus> statuses, int version) {
        return vacancies.values().stream()
                .filter(vacancy -> statuses.contains(vacancy.status()))
                .filter(vacancy -> vacancy.evaluation()
                        .findCriteriaVersion()
                        .filter(v -> v < version)
                        .isPresent())
                .map(vacancy -> new EvaluatedVacancy(
                        Objects.requireNonNull(vacancy.id()),
                        vacancy.evaluation().findCriteriaVersion().orElseThrow(),
                        vacancy.postedAt(),
                        vacancy.discoveredAt()))
                .toList();
    }

    @Override
    public synchronized List<String> findUnscoredIds() {
        return vacancies.values().stream()
                .filter(Vacancy::unscored)
                .map(vacancy -> Objects.requireNonNull(vacancy.id()))
                .toList();
    }

    private Stream<Vacancy> waiting(Waiting waiting, Predicate<Vacancy> wanted) {
        return vacancies.values().stream()
                .filter(vacancy -> vacancy.status() == waiting.queue()
                        && !vacancy.leased(waiting.now(), waiting.criteriaVersion()))
                .filter(wanted)
                .sorted(FRESHEST_FIRST)
                .map(FakeVacancyRepository::copy);
    }

    private static boolean screenedWith(Vacancy vacancy, int criteriaVersion) {
        return vacancy.evaluation()
                .findCriteriaVersion()
                .filter(v -> v == criteriaVersion)
                .isPresent();
    }

    @Override
    public synchronized List<Vacancy> findWithoutCompany() {
        return vacancies.values().stream()
                .filter(vacancy -> vacancy.companyId() == null && vacancy.company() != null)
                .map(FakeVacancyRepository::copy)
                .toList();
    }

    @Override
    public synchronized List<VacancyTrace> findAllTraces() {
        return vacancies.values().stream().map(VacancyTrace::of).toList();
    }

    @Override
    public synchronized List<VacancyTrace> findTraces(Set<VacancyStatus> statuses) {
        return vacancies.values().stream()
                .filter(vacancy -> statuses.contains(vacancy.status()))
                .map(VacancyTrace::of)
                .toList();
    }

    @Override
    public synchronized Map<VacancyStatus, Integer> countEachStatus() {
        Map<VacancyStatus, Integer> counts = new EnumMap<>(VacancyStatus.class);
        vacancies.values().forEach(vacancy -> counts.merge(vacancy.status(), 1, Integer::sum));
        return counts;
    }

    @Override
    public synchronized Map<List<String>, Integer> countFilteredByRules() {
        Map<List<String>, Integer> counts = new HashMap<>();
        Set<String> byCard = vacancies.values().stream()
                .filter(FakeVacancyRepository::filteredByCard)
                .map(Vacancy::id)
                .collect(Collectors.toUnmodifiableSet());
        findTraces(Set.of(VacancyStatus.FILTERED)).stream()
                .filter(trace -> !byCard.contains(trace.id()))
                .forEach(trace -> counts.merge(trace.rules(), 1, Integer::sum));
        return counts;
    }

    @Override
    public synchronized int countFilteredByCard() {
        return (int) vacancies.values().stream()
                .filter(FakeVacancyRepository::filteredByCard)
                .count();
    }

    private static boolean filteredByCard(Vacancy vacancy) {
        return vacancy.status() == VacancyStatus.FILTERED
                && vacancy.evaluation().findFilter().orElseThrow().step() == FilterResult.Step.CARD;
    }

    @Override
    public synchronized Set<String> findStoredIds(Collection<String> ids) {
        return ids.stream().filter(vacancies::containsKey).collect(Collectors.toUnmodifiableSet());
    }

    @Override
    public synchronized Map<String, Integer> countRejectionsSince(Instant since) {
        return vacancies.values().stream()
                .filter(vacancy -> vacancy.status() == VacancyStatus.REJECTED)
                .filter(vacancy -> vacancy.history().stream()
                        .anyMatch(change -> change.to() == VacancyStatus.REJECTED
                                && change.at().isAfter(since)))
                .map(vacancy -> vacancy.rejection().orElseThrow().reason())
                .collect(Collectors.groupingBy(reason -> reason, Collectors.summingInt(reason -> 1)));
    }

    @Override
    public synchronized List<OtherMark> findOtherMarksSince(Instant since) {
        return vacancies.values().stream()
                .map(VacancyTrace::of)
                .filter(trace -> trace.otherMark() != null
                        && trace.evaluatedAt() != null
                        && Objects.requireNonNull(trace.evaluatedAt()).isAfter(since))
                .map(trace -> new OtherMark(
                        Objects.requireNonNull(trace.otherMark()), Objects.requireNonNull(trace.evaluatedAt())))
                .toList();
    }

    @Override
    public synchronized List<Vacancy> findByLeaseBatchId(String batchId) {
        return vacancies.values().stream()
                .filter(vacancy -> vacancy.leasedTo(batchId))
                .map(FakeVacancyRepository::copy)
                .toList();
    }

    @Override
    public synchronized Set<String> findKnownExternalIds(String source, Collection<String> externalIds) {
        return vacancies.values().stream()
                .flatMap(vacancy -> vacancy.sources().stream())
                .filter(ref -> ref.source().equals(source) && externalIds.contains(ref.externalId()))
                .map(SourceRef::externalId)
                .collect(Collectors.toUnmodifiableSet());
    }

    @Override
    public synchronized List<Vacancy> findClosedUnseen(String source, Collection<String> externalIds) {
        return select(vacancy ->
                vacancy.closedReason().filter(ClosedReason.UNSEEN::equals).isPresent()
                        && vacancy.sources().stream()
                                .anyMatch(
                                        ref -> ref.source().equals(source) && externalIds.contains(ref.externalId())));
    }

    @Override
    public synchronized void markSeen(String source, Collection<String> externalIds, Instant seenAt) {
        vacancies.replaceAll((id, vacancy) -> {
            boolean seen = vacancy.sources().stream()
                    .anyMatch(ref -> ref.source().equals(source) && externalIds.contains(ref.externalId()));
            if (!seen) {
                return vacancy;
            }
            return copy(
                    vacancy,
                    id,
                    vacancy.sources().stream()
                            .map(ref -> ref.source().equals(source) && externalIds.contains(ref.externalId())
                                    ? new SourceRef(
                                            ref.source(),
                                            ref.externalId(),
                                            ref.url(),
                                            ref.postedAt(),
                                            seenAt,
                                            null,
                                            ref.logoUrl())
                                    : ref)
                            .toList(),
                    Objects.requireNonNull(vacancy.version()) + 1);
        });
    }

    @Override
    public synchronized void addLogoLinks(String source, Map<String, String> logoByExternalId) {
        vacancies.replaceAll((id, vacancy) -> {
            boolean gains = vacancy.sources().stream().anyMatch(ref -> gainsLogo(ref, source, logoByExternalId));
            if (!gains) {
                return vacancy;
            }
            return copy(
                    vacancy,
                    id,
                    vacancy.sources().stream()
                            .map(ref -> gainsLogo(ref, source, logoByExternalId)
                                    ? ref.withLogo(logoByExternalId.get(ref.externalId()))
                                    : ref)
                            .toList(),
                    Objects.requireNonNull(vacancy.version()) + 1);
        });
    }

    @Override
    public synchronized void shortenRoles(String source, Map<String, String> roleByExternalId) {
        vacancies.replaceAll((id, vacancy) -> {
            SourceRef first = vacancy.sources().getFirst();
            String role = first.source().equals(source) ? roleByExternalId.get(first.externalId()) : null;
            if (role == null
                    || !vacancy.role().startsWith(role)
                    || !ENDING.matcher(vacancy.role().substring(role.length())).lookingAt()) {
                return vacancy;
            }
            return Vacancy.restore(new VacancySnapshot(
                    id,
                    vacancy.companyId(),
                    vacancy.company(),
                    role,
                    vacancy.city(),
                    vacancy.sources(),
                    vacancy.text(),
                    vacancy.attrs(),
                    vacancy.state(),
                    vacancy.evaluation(),
                    vacancy.history(),
                    vacancy.decisions(),
                    vacancy.lease(),
                    vacancy.translation(),
                    vacancy.launchId(),
                    vacancy.duplicateOf(),
                    vacancy.placeIds(),
                    vacancy.watched(),
                    Objects.requireNonNull(vacancy.version()) + 1));
        });
    }

    private static boolean gainsLogo(SourceRef ref, String source, Map<String, String> logoByExternalId) {
        return ref.source().equals(source) && ref.logoUrl() == null && logoByExternalId.containsKey(ref.externalId());
    }

    @Override
    public synchronized Map<String, String> findLogoLinks(Collection<String> companyIds) {
        Map<String, SourceRef> latest = new HashMap<>();
        vacancies.values().stream()
                .filter(vacancy -> vacancy.companyId() != null && companyIds.contains(vacancy.companyId()))
                .forEach(vacancy -> vacancy.sources().stream()
                        .filter(ref -> ref.logoUrl() != null)
                        .forEach(ref -> latest.merge(
                                Objects.requireNonNull(vacancy.companyId()),
                                ref,
                                (one, other) -> other.lastSeenAt().isAfter(one.lastSeenAt()) ? other : one)));
        Map<String, String> links = new HashMap<>();
        latest.forEach((companyId, ref) -> links.put(companyId, Objects.requireNonNull(ref.logoUrl())));
        return links;
    }

    @Override
    public synchronized List<String> findCompaniesWithText(Collection<String> companyIds) {
        Map<String, Instant> taken = new HashMap<>();
        vacancies.values().stream()
                .filter(vacancy -> vacancy.companyId() != null && companyIds.contains(vacancy.companyId()))
                .filter(vacancy -> vacancy.text() != null)
                .forEach(vacancy -> taken.merge(
                        Objects.requireNonNull(vacancy.companyId()),
                        textTakenAt(vacancy),
                        (one, other) -> other.isAfter(one) ? other : one));
        return taken.entrySet().stream()
                .sorted(Map.Entry.<String, Instant>comparingByValue(Comparator.reverseOrder())
                        .thenComparing(Map.Entry.comparingByKey()))
                .map(Map.Entry::getKey)
                .toList();
    }

    private static Instant textTakenAt(Vacancy vacancy) {
        return vacancy.history().stream()
                .filter(change -> change.to() == VacancyStatus.FETCHED)
                .map(StatusChange::at)
                .findFirst()
                .orElse(Instant.MIN);
    }

    @Override
    public synchronized void locate(String placeKey, List<String> placeIds) {
        setPlaces(Set.of(placeKey), placeIds);
    }

    @Override
    public synchronized void clearPlaces(Collection<String> placeKeys) {
        setPlaces(placeKeys, List.of());
    }

    private void setPlaces(Collection<String> placeKeys, List<String> placeIds) {
        vacancies.replaceAll((id, vacancy) -> {
            if (!PlaceKey.of(vacancy.city()).map(placeKeys::contains).orElse(false)) {
                return vacancy;
            }
            Vacancy located = copy(vacancy, id, vacancy.sources(), Objects.requireNonNull(vacancy.version()) + 1);
            located.locate(placeIds);
            return located;
        });
    }

    @Override
    public synchronized Map<String, Long> countBySource(VacancyStatus status) {
        return vacancies.values().stream()
                .filter(vacancy -> vacancy.status() == status)
                .flatMap(vacancy ->
                        vacancy.sources().stream().map(SourceRef::source).distinct())
                .collect(Collectors.groupingBy(source -> source, Collectors.counting()));
    }

    @Override
    public synchronized Map<String, Long> countByPlace() {
        return vacancies.values().stream()
                .flatMap(vacancy -> vacancy.placeIds().stream())
                .collect(Collectors.groupingBy(id -> id, Collectors.counting()));
    }

    @Override
    public synchronized Map<String, Long> countByPlaceKeys(Collection<String> placeKeys) {
        return vacancies.values().stream()
                .flatMap(vacancy -> PlaceKey.of(vacancy.city()).stream())
                .filter(placeKeys::contains)
                .collect(Collectors.groupingBy(key -> key, Collectors.counting()));
    }

    @Override
    public synchronized Optional<Vacancy> findLatestByPlaceKey(String placeKey) {
        return vacancies.values().stream()
                .filter(vacancy ->
                        PlaceKey.of(vacancy.city()).map(placeKey::equals).orElse(false))
                .reduce((first, second) -> second)
                .map(FakeVacancyRepository::copy);
    }

    @Override
    public synchronized Map<String, Long> countComparedByPlaceKeys(Collection<String> placeKeys) {
        return vacancies.values().stream()
                .filter(FakeVacancyRepository::compared)
                .flatMap(vacancy -> PlaceKey.of(vacancy.city()).stream())
                .filter(placeKeys::contains)
                .collect(Collectors.groupingBy(key -> key, Collectors.counting()));
    }

    @Override
    public synchronized Optional<Vacancy> findLatestComparedByPlaceKey(String placeKey) {
        return vacancies.values().stream()
                .filter(FakeVacancyRepository::compared)
                .filter(vacancy ->
                        PlaceKey.of(vacancy.city()).map(placeKey::equals).orElse(false))
                .reduce((first, second) -> second)
                .map(FakeVacancyRepository::copy);
    }

    private static boolean compared(Vacancy vacancy) {
        return vacancy.status() != VacancyStatus.TITLE_REJECTED && !vacancy.companyBlocked();
    }

    @Override
    public synchronized List<String> findCities() {
        return vacancies.values().stream()
                .map(Vacancy::city)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
    }

    private void requireSourcesFree(Vacancy vacancy, String ownId) {
        for (SourceRef ref : vacancy.sources()) {
            boolean taken = vacancies.entrySet().stream()
                    .filter(entry -> !entry.getKey().equals(ownId))
                    .flatMap(entry -> entry.getValue().sources().stream())
                    .anyMatch(other -> other.source().equals(ref.source())
                            && other.externalId().equals(ref.externalId()));
            if (taken) {
                throw new DuplicateVacancyException(
                        StoreRefusal.DUPLICATE_VACANCY.with(ref.source() + ":" + ref.externalId()));
            }
        }
    }

    private static Vacancy copy(Vacancy vacancy) {
        return copy(vacancy, Objects.requireNonNull(vacancy.id()), vacancy.sources(), vacancy.version());
    }

    private static Vacancy copy(Vacancy vacancy, String id, List<SourceRef> sources, Long version) {
        return Vacancy.restore(new VacancySnapshot(
                id,
                vacancy.companyId(),
                vacancy.company(),
                vacancy.role(),
                vacancy.city(),
                sources,
                vacancy.text(),
                vacancy.attrs(),
                vacancy.state(),
                vacancy.evaluation(),
                vacancy.history(),
                vacancy.decisions(),
                vacancy.lease(),
                vacancy.translation(),
                vacancy.launchId(),
                vacancy.duplicateOf(),
                vacancy.placeIds(),
                vacancy.watched(),
                version));
    }
}
