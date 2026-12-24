package io.github.akolpako.jobscrawler.application.evaluation;

import io.github.akolpako.jobscrawler.application.company.CompanyFacts;
import io.github.akolpako.jobscrawler.application.place.SpellingQueue;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.Batch;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.BuiltInTake;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.CriteriaChangedException;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.CriteriaNotConfiguredException;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.EvaluateUseCase;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.EvaluationActivity;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.EvaluationStage;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.FilterSubmission;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.RatingSubmission;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.Submitted;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.UnknownBatchException;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.VerdictsRefusedException;
import io.github.akolpako.jobscrawler.application.port.in.place.LocateVacanciesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.place.PlaceCandidate;
import io.github.akolpako.jobscrawler.application.port.in.place.SpellingAnswer;
import io.github.akolpako.jobscrawler.application.port.in.place.SpellingBatch;
import io.github.akolpako.jobscrawler.application.port.in.place.SpellingOutcome;
import io.github.akolpako.jobscrawler.application.port.in.place.VacancyCity;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CriteriaRepository;
import io.github.akolpako.jobscrawler.application.port.out.run.RunRepository;
import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyRepository;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.Waiting;
import io.github.akolpako.jobscrawler.application.shared.OptimisticRetry;
import io.github.akolpako.jobscrawler.application.vacancy.VacancyChanges;
import io.github.akolpako.jobscrawler.domain.company.Company;
import io.github.akolpako.jobscrawler.domain.evaluation.CriteriaVersion;
import io.github.akolpako.jobscrawler.domain.evaluation.RatingRejection;
import io.github.akolpako.jobscrawler.domain.evaluation.RatingVerdict;
import io.github.akolpako.jobscrawler.domain.place.CityPlaces;
import io.github.akolpako.jobscrawler.domain.place.SpellingLease;
import io.github.akolpako.jobscrawler.domain.run.Run;
import io.github.akolpako.jobscrawler.domain.run.RunCounters;
import io.github.akolpako.jobscrawler.domain.run.RunStatus;
import io.github.akolpako.jobscrawler.domain.shared.Actor;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import io.github.akolpako.jobscrawler.domain.shared.Message;
import io.github.akolpako.jobscrawler.domain.vacancy.Lease;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

/**
 * Hands out batches of vacancies to the agent and takes its verdicts. A lease is a field of the vacancy, written
 * with the vacancy's version: of two instances taking one vacancy only one succeeds, and leases outlive a restart.
 * A lease that ran out is not cleared, the vacancy is simply free again.
 */
public class EvaluationService implements EvaluateUseCase {

    static final Duration LEASE = Duration.ofMinutes(LEASE_MINUTES);

    /**
     * The most characters of vacancy texts in one batch. A larger tool answer is put in a file by Claude Code, and the
     * filter agent cannot read files: ten long texts came to about 55 KB.
     */
    static final int MAX_BATCH_TEXT = 30_000;

    /** About how many characters a known place takes in a batch besides its name. */
    private static final int PLACE_CHARACTERS = 80;

    /** About how many characters a spelling takes in a batch besides its own and its example's role. */
    private static final int SPELLING_CHARACTERS = 160;

    /** About how many characters a candidate takes in a batch besides the names of it and of its region. */
    private static final int CANDIDATE_CHARACTERS = 170;

    /** How many times a batch reads the queue when other batches took every vacancy it read. */
    private static final int READS = 3;

    private final VacancyRepository vacancies;
    private final CriteriaRepository criteria;
    private final CompanyFacts companies;
    private final RunRepository runs;
    private final Clock clock;
    private final StageQueue queue;
    private final StageJournal journal;
    private final SpellingQueue spellings;
    private final LocateVacanciesUseCase cities;

    /**
     * @param spellings the spellings of places a filter batch hands out besides its vacancies
     * @param cities    names the places of the vacancies of a batch
     */
    public EvaluationService(
            EvaluationStores stores,
            CompanyFacts companies,
            SpellingQueue spellings,
            LocateVacanciesUseCase cities,
            Clock clock) {
        this.vacancies = stores.vacancies();
        this.criteria = stores.criteria();
        this.companies = companies;
        this.runs = stores.runs();
        this.clock = clock;
        this.spellings = spellings;
        this.cities = cities;
        this.queue = new StageQueue(vacancies);
        this.journal = new StageJournal(runs, vacancies, queue);
    }

    @Override
    public Optional<Batch> nextBatch(
            EvaluationStage stage,
            int size,
            @Nullable String model,
            Set<String> exclude,
            @Nullable BuiltInTake builtIn) {
        if (size < 1 || size > MAX_BATCH) {
            throw new InvalidValueException(EvaluationServiceRefusal.BATCH_SIZE.with(MAX_BATCH, size));
        }
        String named = model == null ? null : Run.checkModel(model);
        Instant now = clock.instant();
        CriteriaVersion active = criteria.findActive().orElseThrow(CriteriaNotConfiguredException::new);
        journal.settle(stage, active, now);
        String id = UUID.randomUUID().toString();
        Instant until = now.plus(LEASE);
        Lease lease = new Lease(id, stage.queue(), active.version(), until);
        SpellingBatch places = stage == EvaluationStage.FILTER
                ? spellings.lease(new SpellingLease(id, until), SPELLINGS, exclude)
                : SpellingBatch.NONE;
        int mostByMoney = builtIn == null ? Integer.MAX_VALUE : builtIn.mostByMoney();
        List<Vacancy> taken = takeFromQueue(
                stage, active, new Room(size, mostByMoney, MAX_BATCH_TEXT - charactersOf(places), exclude), lease);
        if (taken == null) {
            return Optional.of(new Batch(id, stage, until, active, List.of(), List.of(), places, Map.of()));
        }
        if (taken.isEmpty() && places.spellings().isEmpty()) {
            journal.settle(stage, active, now);
            return Optional.empty();
        }
        if (taken.isEmpty()) {
            return Optional.of(new Batch(id, stage, until, active, taken, List.of(), places, Map.of()));
        }
        journal.countTaken(stage, now, builtIn == null ? null : builtIn.runId(), run -> {
            RunCounters counted = run.counters();
            run.count(RunCounters.evaluation(counted.taken() + taken.size(), counted.submitted(), counted.rejected()));
            if (named != null) {
                run.takenBy(named);
            }
            return run;
        });
        Map<String, CityPlaces> located =
                cities.placesOf(taken.stream().map(VacancyCity::of).toList());
        return Optional.of(new Batch(id, stage, until, active, taken, companies.of(taken), places, located));
    }

    @Override
    public int release(String batchId, List<String> vacancyIds) {
        Set<String> named = Set.copyOf(vacancyIds);
        int released = 0;
        for (Vacancy member : vacancies.findByLeaseBatchId(batchId)) {
            if (named.isEmpty() || named.contains(idOf(member))) {
                released += release(member, batchId) ? 1 : 0;
            }
        }
        if (named.isEmpty()) {
            spellings.release(batchId);
        }
        return released;
    }

    @Override
    public List<EvaluationActivity> activity() {
        Optional<CriteriaVersion> active = criteria.findActive();
        Instant now = clock.instant();
        List<EvaluationActivity> stages = new ArrayList<>();
        for (EvaluationStage stage : EvaluationStage.values()) {
            active.ifPresent(version -> journal.settle(stage, version, now));
            int waiting = (int) vacancies.countByStatus(stage.queue());
            int leased = active.map(
                            version -> (int) vacancies.countLeased(new Waiting(stage.queue(), version.version(), now)))
                    .orElse(0);
            Optional<Run> latest = runs.findLatest(stage.runStage());
            Run open = latest.filter(run -> run.status() == RunStatus.RUNNING).orElse(null);
            Instant lastSubmittedAt = runs.findLatestSubmitted(stage.runStage())
                    .map(Run::lastSubmittedAt)
                    .orElse(null);
            stages.add(
                    new EvaluationActivity(stage, waiting, leased, lastSubmittedAt, open == null ? null : open.id()));
        }
        return stages;
    }

    @Override
    public Submitted submitFilter(
            String batchId,
            List<FilterSubmission> verdicts,
            List<SpellingAnswer> places,
            Set<String> refusedPlaces,
            Actor by) {
        if (verdicts.isEmpty() && places.isEmpty() && refusedPlaces.isEmpty()) {
            throw new InvalidValueException(EvaluationServiceRefusal.NOTHING_SUBMITTED.with());
        }
        @Nullable Submitted checked = verdicts.isEmpty() ? placesOnly(batchId) : null;
        List<SpellingOutcome> answered = places.isEmpty() ? List.of() : spellings.answer(batchId, places);
        boolean tellsPlaces = by == Actor.AGENT && !(places.isEmpty() && refusedPlaces.isEmpty());
        Submitted submitted =
                checked != null ? checked : filterVerdicts(batchId, verdicts, by, tellsPlaces ? answered : null);
        List<String> unanswered = submitted.pending() == 0
                ? spellings.releaseExcept(batchId, answeredKeys(places, refusedPlaces))
                : List.of();
        return new Submitted(submitted.accepted(), submitted.skipped(), submitted.pending(), answered, unanswered);
    }

    /**
     * Taken after the call's place answers, so a reject by a city weighs the places just given.
     *
     * @param places what a refusal of the verdicts tells of those answers; {@code null} when it tells nothing: the call
     *     had none, or is of the built-in run, which sends its places in calls of their own
     */
    private Submitted filterVerdicts(
            String batchId, List<FilterSubmission> verdicts, Actor by, @Nullable List<SpellingOutcome> places) {
        Verdicts<FilterSubmission> filter = new Verdicts<>(
                EvaluationStage.FILTER, FilterSubmission::vacancyId, (vacancy, submission, active, city, now) -> {
                    vacancy.requireRole(submission.role());
                    vacancy.acceptFilter(submission.verdict(), active, city, by, now);
                });
        if (places == null) {
            return submit(batchId, by, verdicts, filter);
        }
        boolean noneStored = true;
        try {
            Checked checked = check(batchId, verdicts, filter);
            noneStored = false;
            return store(batchId, by, verdicts, filter, checked);
        } catch (InvalidValueException e) {
            throw new VerdictsRefusedException(besidePlaces(e), noneStored, places);
        } catch (UnknownBatchException
                | CriteriaChangedException
                | CriteriaNotConfiguredException
                | ConcurrentUpdateException e) {
            throw new VerdictsRefusedException(e, noneStored, places);
        }
    }

    /** The refusal without its claim that nothing was stored: places of the call may be. */
    private static InvalidValueException besidePlaces(InvalidValueException refusal) {
        Message message = refusal.message();
        if (message.key() != EvaluationServiceRefusal.FOREIGN_VACANCIES) {
            return refusal;
        }
        return new InvalidValueException(
                new Message(EvaluationServiceRefusal.FOREIGN_VACANCIES_WITH_PLACES, message.args()), refusal);
    }

    private static Set<String> answeredKeys(List<SpellingAnswer> places, Set<String> refusedPlaces) {
        Set<String> keys = places.stream().map(SpellingAnswer::key).collect(Collectors.toCollection(HashSet::new));
        keys.addAll(refusedPlaces);
        return keys;
    }

    @Override
    public void recordRefusal(EvaluationStage stage, String refusal) {
        Instant now = clock.instant();
        journal.change(stage, now, run -> {
            run.addError(refusal);
            return run;
        });
        criteria.findActive().ifPresent(active -> journal.settle(stage, active, now));
    }

    /** A call with answers on places alone; the batch is known while it holds a vacancy or a spelling. */
    private Submitted placesOnly(String batchId) {
        Instant now = clock.instant();
        List<Vacancy> members = vacancies.findByLeaseBatchId(batchId);
        boolean live = members.stream()
                .anyMatch(vacancy -> Objects.requireNonNull(vacancy.lease()).unexpired(now));
        if (!live && !spellings.holds(batchId)) {
            throw new UnknownBatchException(batchId);
        }
        return new Submitted(List.of(), List.of(), members.size());
    }

    /**
     * About how many characters the spellings and the known places add to the agent's answer, which the texts of
     * the vacancies make room for: ids, kinds and the names of the fields come to some 80 characters a place.
     */
    private static int charactersOf(SpellingBatch places) {
        int known = places.known().stream()
                .mapToInt(place -> place.name().length() + PLACE_CHARACTERS)
                .sum();
        int spelled = places.spellings().stream()
                .mapToInt(task ->
                        task.spelling().raw().length() + task.example().role().length() + SPELLING_CHARACTERS)
                .sum();
        int offered = places.spellings().stream()
                .flatMap(task -> task.candidates().stream())
                .mapToInt(EvaluationService::charactersOf)
                .sum();
        return known + spelled + offered;
    }

    /** The name stands twice, on its own and in the path; the path by an id is shorter and counts the same. */
    private static int charactersOf(PlaceCandidate candidate) {
        String region = candidate.region();
        return 2 * candidate.name().length() + (region == null ? 0 : 2 * region.length()) + CANDIDATE_CHARACTERS;
    }

    @Override
    public Submitted submitRating(String batchId, List<RatingSubmission> ratings, Actor by) {
        return submit(
                batchId,
                by,
                ratings,
                new Verdicts<>(
                        EvaluationStage.RATING,
                        RatingSubmission::vacancyId,
                        (vacancy, submission, active, city, now) -> {
                            RatingRejection rejection = submission.rejection();
                            if (rejection == null) {
                                rate(vacancy, submission, active, by, now);
                            } else {
                                vacancy.rejectAtRating(rejection, active, city, by, now);
                            }
                        }));
    }

    private void rate(Vacancy vacancy, RatingSubmission submission, CriteriaVersion active, Actor by, Instant now) {
        RatingVerdict verdict = Objects.requireNonNull(submission.verdict(), "a rating without rejection");
        Company company = companies.of(vacancy);
        vacancy.rate(verdict, active, companies.flags(company), by, now);
        if (company != null && company.watched()) {
            vacancy.watchWithCompany();
        }
    }

    private <S> Submitted submit(String batchId, Actor by, List<S> submissions, Verdicts<S> verdicts) {
        return store(batchId, by, submissions, verdicts, check(batchId, submissions, verdicts));
    }

    /** Whatever refuses a call as a whole, before anything of its verdicts is stored. */
    private <S> Checked check(String batchId, List<S> submissions, Verdicts<S> verdicts) {
        Instant now = clock.instant();
        EvaluationStage stage = verdicts.stage();
        List<Vacancy> members = liveMembers(batchId, stage, now);
        CriteriaVersion active = criteriaOf(batchId, stage, members, now);
        requireInBatch(submissions.stream().map(verdicts.vacancyId()).toList(), idsOf(members));
        Map<String, CityPlaces> places =
                cities.placesOf(members.stream().map(VacancyCity::of).toList());
        Judged judged = new Judged(active, places, now);
        return new Checked(members, judged, checkAll(submissions, verdicts, judged));
    }

    private <S> Submitted store(String batchId, Actor by, List<S> submissions, Verdicts<S> verdicts, Checked checked) {
        EvaluationStage stage = verdicts.stage();
        List<Vacancy> members = checked.members();
        Judged judged = checked.judged();
        Set<String> filteredOut = checked.filteredOut();
        CriteriaVersion active = judged.active();
        Instant now = judged.now();

        Tally expected = expectedToStore(submissions, verdicts, members, filteredOut);
        Run counted = expected.submitted() == 0
                ? null
                : journal.countSubmitted(stage, now, by, run -> {
                            run.submitted(expected.submitted(), expected.rejected(), now);
                            return run;
                        })
                        .orElse(null);
        List<Vacancy> accepted = new ArrayList<>();
        List<String> skipped = new ArrayList<>();
        for (S submission : submissions) {
            Vacancy stored = storeOne(batchId, submission, verdicts, judged);
            if (stored == null) {
                skipped.add(verdicts.vacancyId().apply(submission));
            } else {
                accepted.add(stored);
            }
        }
        recount(stage, by, counted, Tally.of(accepted).minus(expected), now);
        int pending = vacancies.findByLeaseBatchId(batchId).size();
        journal.settle(stage, active, now);
        return new Submitted(accepted, skipped, pending);
    }

    /**
     * How many of the submissions are for members still in the stage's queue. They are counted before they are
     * stored, while the batch's leases keep the stage's record open: storing the last one frees the last lease, and a
     * read of the pipeline right after it may end the record.
     */
    private static <S> Tally expectedToStore(
            List<S> submissions, Verdicts<S> verdicts, List<Vacancy> members, Set<String> filteredOut) {
        Set<String> inQueue = members.stream()
                .filter(member -> member.status() == verdicts.stage().queue())
                .map(EvaluationService::idOf)
                .collect(Collectors.toSet());
        List<String> ids = submissions.stream()
                .map(verdicts.vacancyId())
                .filter(inQueue::contains)
                .toList();
        return new Tally(
                ids.size(), (int) ids.stream().filter(filteredOut::contains).count());
    }

    private void recount(EvaluationStage stage, Actor by, @Nullable Run counted, Tally more, Instant now) {
        if (more.isNone()) {
            return;
        }
        if (counted == null) {
            journal.countSubmitted(stage, now, by, run -> {
                run.submitted(more.submitted(), more.rejected(), now);
                return run;
            });
            return;
        }
        journal.recount(counted, more.submitted(), more.rejected(), now);
    }

    private List<Vacancy> liveMembers(String batchId, EvaluationStage stage, Instant now) {
        List<Vacancy> members = vacancies.findByLeaseBatchId(batchId).stream()
                .filter(vacancy -> {
                    Lease lease = Objects.requireNonNull(vacancy.lease());
                    return lease.queue() == stage.queue() && lease.unexpired(now);
                })
                .toList();
        if (members.isEmpty()) {
            throw new UnknownBatchException(batchId);
        }
        return members;
    }

    /** The active criteria, when the batch was leased with them; otherwise the batch is released. */
    private CriteriaVersion criteriaOf(String batchId, EvaluationStage stage, List<Vacancy> members, Instant now) {
        CriteriaVersion active = criteria.findActive().orElseThrow(CriteriaNotConfiguredException::new);
        int leasedWith = Objects.requireNonNull(members.getFirst().lease()).criteriaVersion();
        if (leasedWith == active.version()) {
            return active;
        }
        members.forEach(member -> release(member, batchId));
        journal.settle(stage, active, now);
        throw new CriteriaChangedException(batchId, leasedWith, active.version());
    }

    private static Set<String> idsOf(List<Vacancy> members) {
        Set<String> ids = new HashSet<>();
        members.forEach(member -> ids.add(idOf(member)));
        return ids;
    }

    private static void requireInBatch(List<String> ids, Set<String> batch) {
        Set<String> seen = new HashSet<>();
        List<String> repeated =
                ids.stream().filter(id -> !seen.add(id)).distinct().toList();
        if (!repeated.isEmpty()) {
            throw new InvalidValueException(EvaluationServiceRefusal.REPEATED_VACANCIES.with(repeated.toString()));
        }
        List<String> foreign = ids.stream().filter(id -> !batch.contains(id)).toList();
        if (!foreign.isEmpty()) {
            throw new InvalidValueException(EvaluationServiceRefusal.FOREIGN_VACANCIES.with(
                    foreign.toString(), batch.stream().sorted().toList().toString()));
        }
    }

    /**
     * Applies every verdict to a copy, so that an invalid one fails the call before the first one is stored.
     *
     * @return the ids of the vacancies whose verdict filters them out
     */
    private <S> Set<String> checkAll(List<S> submissions, Verdicts<S> verdicts, Judged judged) {
        Set<String> filteredOut = new HashSet<>();
        for (S submission : submissions) {
            String id = verdicts.vacancyId().apply(submission);
            Vacancy copy = vacancies.findById(id).orElse(null);
            if (copy == null || copy.status() != verdicts.stage().queue()) {
                continue;
            }
            try {
                judged.apply(verdicts, copy, submission);
            } catch (InvalidValueException e) {
                throw new InvalidValueException(EvaluationServiceRefusal.VACANCY_REFUSED.with(id, e.message()), e);
            }
            if (copy.status() == VacancyStatus.FILTERED) {
                filteredOut.add(id);
            }
        }
        return filteredOut;
    }

    /**
     * Releases the vacancy's lease and stores the verdict with it.
     *
     * @return {@code null} when the vacancy is gone, no longer leased to the batch or left the stage's queue
     */
    private <S> @Nullable Vacancy storeOne(String batchId, S submission, Verdicts<S> verdicts, Judged judged) {
        String id = verdicts.vacancyId().apply(submission);
        return OptimisticRetry.call(() -> {
            Vacancy vacancy = vacancies.findById(id).orElse(null);
            if (vacancy == null || !vacancy.leasedTo(batchId)) {
                return null;
            }
            vacancy.releaseLease();
            if (vacancy.status() != verdicts.stage().queue()) {
                vacancies.update(vacancy);
                return null;
            }
            judged.apply(verdicts, vacancy, submission);
            return vacancies.update(vacancy);
        });
    }

    /**
     * Leases the next waiting vacancies. When other batches took every vacancy read, the queue is read again, up to
     * {@value #READS} times, so that an empty batch means an empty queue rather than a lost race.
     *
     * @return {@code null} when the first company waiting is larger than the money left pays for: none is taken
     */
    private @Nullable List<Vacancy> takeFromQueue(
            EvaluationStage stage, CriteriaVersion active, Room room, Lease lease) {
        for (int read = 1; read <= READS; read++) {
            List<Vacancy> window = queue.takeable(
                    stage,
                    active,
                    clock.instant(),
                    window(room.size()) + room.exclude().size());
            if (window.stream().allMatch(vacancy -> room.exclude().contains(idOf(vacancy)))) {
                return List.of();
            }
            List<List<Vacancy>> groups = groups(
                    stage,
                    window.stream()
                            .filter(vacancy -> !room.exclude().contains(idOf(vacancy)))
                            .toList());
            if (groups.getFirst().size() > room.mostByMoney()) {
                return null;
            }
            List<Vacancy> taken = take(groups, room, lease);
            if (!taken.isEmpty()) {
                return taken;
            }
        }
        return List.of();
    }

    /**
     * How many waiting vacancies to read for a batch of {@code size}: twice as many and one more, so that vacancies
     * another instance takes meanwhile still leave a full batch, and the group after the last that fits is known.
     */
    private static int window(int size) {
        return 2 * size + 1;
    }

    /** A filter batch takes vacancies one by one, a rating batch whole companies. */
    private static List<List<Vacancy>> groups(EvaluationStage stage, List<Vacancy> queue) {
        if (stage == EvaluationStage.FILTER) {
            return queue.stream().map(List::of).toList();
        }
        Map<String, List<Vacancy>> byCompany = new LinkedHashMap<>();
        for (Vacancy vacancy : queue) {
            String companyId = vacancy.companyId();
            String key = companyId == null ? "vacancy:" + idOf(vacancy) : companyId;
            byCompany.computeIfAbsent(key, k -> new ArrayList<>()).add(vacancy);
        }
        return List.copyOf(byCompany.values());
    }

    /**
     * Leases whole groups in queue order while they fit in the room, the first one even when it does not. A vacancy
     * another batch took meanwhile is passed over.
     */
    private List<Vacancy> take(List<List<Vacancy>> groups, Room room, Lease lease) {
        List<Vacancy> taken = new ArrayList<>();
        int characters = 0;
        for (List<Vacancy> group : groups) {
            int groupCharacters =
                    group.stream().mapToInt(EvaluationService::textLength).sum();
            if (!taken.isEmpty()
                    && (taken.size() + group.size() > room.size()
                            || characters + groupCharacters > room.characters())) {
                break;
            }
            for (Vacancy vacancy : group) {
                vacancy.lease(lease);
                try {
                    Vacancy leased = vacancies.update(vacancy);
                    taken.add(leased);
                    characters += textLength(leased);
                } catch (ConcurrentUpdateException e) {
                    // Another batch took it, or it changed: not this batch's.
                }
            }
        }
        return taken;
    }

    private static int textLength(Vacancy vacancy) {
        String text = vacancy.text();
        return text == null ? 0 : text.length();
    }

    private boolean release(Vacancy found, String batchId) {
        return VacancyChanges.change(vacancies, found, vacancy -> vacancy.leasedTo(batchId), Vacancy::releaseLease);
    }

    private static String idOf(Vacancy vacancy) {
        return Objects.requireNonNull(vacancy.id(), "stored vacancy has no id");
    }

    /**
     * How much a batch may hold.
     *
     * @param size        vacancies
     * @param mostByMoney vacancies the money left of a built-in run pays for, a whole first company included
     * @param characters  of their texts, {@link #MAX_BATCH_TEXT} less what the spellings of places take
     * @param exclude     ids of vacancies the batch passes over
     */
    private record Room(int size, int mostByMoney, int characters, Set<String> exclude) {}

    /** A number of verdicts and how many of them filtered their vacancy out. */
    private record Tally(int submitted, int rejected) {

        static Tally of(List<Vacancy> stored) {
            return new Tally(stored.size(), (int) stored.stream()
                    .filter(vacancy -> vacancy.status() == VacancyStatus.FILTERED)
                    .count());
        }

        Tally minus(Tally other) {
            return new Tally(submitted - other.submitted, rejected - other.rejected);
        }

        boolean isNone() {
            return submitted == 0 && rejected == 0;
        }
    }

    /** What the checks of a call found: the batch's vacancies, what to judge with, and whom the verdicts filter out. */
    private record Checked(List<Vacancy> members, Judged judged, Set<String> filteredOut) {}

    /** What one stage does with a submission: whose vacancy it is and how it changes the vacancy. */
    private record Verdicts<S>(EvaluationStage stage, Function<S, String> vacancyId, Verdict<S> verdict) {}

    @FunctionalInterface
    private interface Verdict<S> {

        void apply(Vacancy vacancy, S submission, CriteriaVersion active, CityPlaces city, Instant now);
    }

    /** What the verdicts of one call are applied with: the active criteria, the places of the batch and the time. */
    private record Judged(CriteriaVersion active, Map<String, CityPlaces> places, Instant now) {

        <S> void apply(Verdicts<S> verdicts, Vacancy vacancy, S submission) {
            CityPlaces city = places.getOrDefault(idOf(vacancy), CityPlaces.UNRECOGNISED);
            verdicts.verdict().apply(vacancy, submission, active, city, now);
        }
    }
}
