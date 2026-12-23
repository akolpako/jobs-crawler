package io.github.akolpako.jobscrawler.application.fake;

import io.github.akolpako.jobscrawler.application.port.out.run.DuplicateRunException;
import io.github.akolpako.jobscrawler.application.port.out.run.RunRepository;
import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.application.port.out.shared.Paging;
import io.github.akolpako.jobscrawler.application.port.out.shared.ResultPage;
import io.github.akolpako.jobscrawler.application.port.out.shared.StoreRefusal;
import io.github.akolpako.jobscrawler.domain.run.Run;
import io.github.akolpako.jobscrawler.domain.run.RunMark;
import io.github.akolpako.jobscrawler.domain.run.RunSnapshot;
import io.github.akolpako.jobscrawler.domain.run.RunStage;
import io.github.akolpako.jobscrawler.domain.run.RunStatus;
import io.github.akolpako.jobscrawler.domain.run.SourceRequest;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

/** Thread-safe, so tests can run use cases in parallel over it. */
public final class FakeRunRepository implements RunRepository {

    private static final Set<RunMark> INCOMPLETE_SEARCH =
            Set.of(RunMark.BLOCKED, RunMark.THROTTLED, RunMark.BUDGET, RunMark.SKIPPED, RunMark.EMPTY, RunMark.STOPPED);
    private static final Set<RunMark> NOT_COLLECTED = Set.of(RunMark.SKIPPED, RunMark.BLOCKED);

    private final Map<String, Run> runs = new LinkedHashMap<>();
    private int nextId = 1;

    @Override
    public synchronized Run insert(Run run) {
        if (run.id() != null) {
            throw new IllegalArgumentException("Run " + run.id() + " is already stored");
        }
        if (run.version() != null) {
            throw new IllegalArgumentException("A new run has no version");
        }
        requireNoOpenTwin(run, null);
        String id = "r" + nextId++;
        Run stored = copy(run, id, 0L);
        runs.put(id, stored);
        return copy(stored);
    }

    @Override
    public synchronized Run update(Run run) {
        String id = run.id();
        if (id == null) {
            throw new IllegalArgumentException("Run is not stored yet");
        }
        Long version = run.version();
        if (version == null) {
            throw new IllegalArgumentException("Run " + id + " has no version");
        }
        Run current = runs.get(id);
        if (current == null || !version.equals(current.version())) {
            throw new ConcurrentUpdateException(StoreRefusal.RUN_CHANGED.with(id));
        }
        Run stored = copy(run, id, version + 1);
        runs.put(id, stored);
        return copy(stored);
    }

    @Override
    public synchronized Optional<Run> findById(String id) {
        return Optional.ofNullable(runs.get(id)).map(FakeRunRepository::copy);
    }

    /** @return the stored run {@code id}; throws when there is none */
    public Run get(String id) {
        return findById(id).orElseThrow(() -> new IllegalStateException("Run " + id + " is not stored"));
    }

    @Override
    public synchronized List<Run> findByStatus(RunStatus status) {
        return runs.values().stream()
                .filter(run -> run.status() == status)
                .sorted(Comparator.comparing(Run::startedAt))
                .map(FakeRunRepository::copy)
                .toList();
    }

    @Override
    public synchronized ResultPage<Run> findRecent(Paging paging) {
        List<Run> items = runs.values().stream()
                .sorted(Comparator.comparing(Run::startedAt).reversed())
                .skip(paging.offset())
                .limit(paging.size())
                .map(FakeRunRepository::listed)
                .toList();
        return new ResultPage<>(items, paging, runs.size());
    }

    @Override
    public synchronized List<Run> findRecentSearched(String source, int limit) {
        return searched(source)
                .sorted(Comparator.comparing(Run::startedAt).reversed())
                .limit(limit)
                .map(FakeRunRepository::listed)
                .toList();
    }

    @Override
    public synchronized List<Instant> findSearchedSince(String source, Instant after) {
        return searched(source)
                .map(Run::startedAt)
                .filter(startedAt -> startedAt.isAfter(after))
                .sorted()
                .toList();
    }

    private Stream<Run> searched(String source) {
        return runs.values().stream()
                .filter(run -> run.stage() == RunStage.COLLECT && source.equals(run.source()))
                .filter(run -> !run.dryRun() && run.status() == RunStatus.OK)
                .filter(run -> Collections.disjoint(run.marks(), INCOMPLETE_SEARCH));
    }

    @Override
    public synchronized Optional<Run> findLatestCollected() {
        return runs.values().stream()
                .filter(run -> run.stage() == RunStage.COLLECT && !run.dryRun() && run.status() == RunStatus.OK)
                .filter(run ->
                        run.marks().contains(RunMark.STOPPED) || Collections.disjoint(run.marks(), NOT_COLLECTED))
                .reduce((first, second) -> second.startedAt().isBefore(first.startedAt()) ? first : second)
                .map(FakeRunRepository::copy);
    }

    @Override
    public synchronized Optional<Run> findLatestSubmitted(RunStage stage) {
        return runs.values().stream()
                .filter(run -> run.stage() == stage && run.lastSubmittedAt() != null)
                .reduce((first, second) -> second.startedAt().isBefore(first.startedAt()) ? first : second)
                .map(FakeRunRepository::copy);
    }

    @Override
    public synchronized List<Run> findStartedSince(RunStage stage, Instant since) {
        return runs.values().stream()
                .filter(run -> run.stage() == stage && !run.startedAt().isBefore(since))
                .sorted(Comparator.comparing(Run::startedAt).reversed())
                .map(FakeRunRepository::listed)
                .toList();
    }

    @Override
    public synchronized ResultPage<Run> findRecent(RunStage stage, Paging paging) {
        List<Run> ofStage =
                runs.values().stream().filter(run -> run.stage() == stage).toList();
        List<Run> items = ofStage.stream()
                .sorted(Comparator.comparing(Run::startedAt).reversed())
                .skip(paging.offset())
                .limit(paging.size())
                .map(FakeRunRepository::listed)
                .toList();
        return new ResultPage<>(items, paging, ofStage.size());
    }

    @Override
    public synchronized ResultPage<List<Run>> findLaunches(Paging paging) {
        Map<String, List<Run>> launches = new LinkedHashMap<>();
        runs.forEach((id, run) -> {
            if (run.stage() == RunStage.COLLECT) {
                String launch = run.launchId();
                launches.computeIfAbsent(launch == null ? id : launch, key -> new ArrayList<>())
                        .add(listed(run));
            }
        });
        Comparator<List<Run>> byStart = Comparator.comparing(launch -> launch.stream()
                .map(Run::startedAt)
                .min(Comparator.naturalOrder())
                .orElseThrow());
        List<List<Run>> items = launches.values().stream()
                .sorted(byStart.reversed())
                .skip(paging.offset())
                .limit(paging.size())
                .map(launch -> launch.stream()
                        .sorted(Comparator.comparing(run -> Objects.requireNonNullElse(run.source(), "")))
                        .toList())
                .toList();
        return new ResultPage<>(items, paging, launches.size());
    }

    @Override
    public synchronized List<Run> findLaunch(String launchId) {
        return runs.entrySet().stream()
                .filter(entry -> entry.getValue().stage() == RunStage.COLLECT)
                .filter(entry -> launchId.equals(
                        Objects.requireNonNullElse(entry.getValue().launchId(), entry.getKey())))
                .map(entry -> listed(entry.getValue()))
                .sorted(Comparator.comparing(run -> Objects.requireNonNullElse(run.source(), "")))
                .toList();
    }

    @Override
    public synchronized boolean isStopRequested(String id) {
        Run run = runs.get(id);
        return run != null && run.stopRequested();
    }

    /** On equal starts, the run stored last wins, as the later id does in Mongo. */
    @Override
    public synchronized Optional<Run> findLatest(RunStage stage) {
        return runs.values().stream()
                .filter(run -> run.stage() == stage)
                .reduce((first, second) -> second.startedAt().isBefore(first.startedAt()) ? first : second)
                .map(FakeRunRepository::copy);
    }

    @Override
    public synchronized Optional<Run> findLatest(RunStage stage, String source) {
        return runs.values().stream()
                .filter(run -> run.stage() == stage && source.equals(run.source()))
                .reduce((first, second) -> second.startedAt().isBefore(first.startedAt()) ? first : second)
                .map(FakeRunRepository::copy);
    }

    @Override
    public synchronized Optional<Run> findLastAttempt(String source) {
        return runs.values().stream()
                .filter(run -> run.stage() == RunStage.COLLECT)
                .filter(run -> source.equals(run.source()))
                .filter(run -> !run.marks().contains(RunMark.SKIPPED))
                .max(Comparator.comparing(Run::startedAt))
                .map(FakeRunRepository::copy);
    }

    @Override
    public synchronized List<Run> findRecentAttempts(String source, int limit) {
        return runs.values().stream()
                .filter(run -> run.stage() == RunStage.COLLECT)
                .filter(run -> source.equals(run.source()))
                .filter(run -> !run.marks().contains(RunMark.SKIPPED))
                .filter(run -> run.counters().requests() > 0 || run.marks().contains(RunMark.BLOCKED))
                .sorted(Comparator.comparing(Run::startedAt).reversed())
                .limit(limit)
                .map(FakeRunRepository::listed)
                .toList();
    }

    private void requireNoOpenTwin(Run run, String ownId) {
        if (run.status() != RunStatus.RUNNING) {
            return;
        }
        boolean twin = runs.entrySet().stream()
                .filter(entry -> !entry.getKey().equals(ownId))
                .map(Map.Entry::getValue)
                .anyMatch(other -> other.status() == RunStatus.RUNNING
                        && other.stage() == run.stage()
                        && Objects.equals(other.source(), run.source())
                        && Objects.equals(other.builtInRunId(), run.builtInRunId()));
        if (twin) {
            throw new DuplicateRunException(
                    StoreRefusal.DUPLICATE_RUN_OF_SOURCE.with(run.stage().toString(), String.valueOf(run.source())));
        }
    }

    private static Run copy(Run run) {
        return copy(run, Objects.requireNonNull(run.id()), run.version());
    }

    private static Run listed(Run run) {
        List<SourceRequest> sent = run.requests();
        return copy(run, Objects.requireNonNull(run.id()), null, sent.isEmpty() ? sent : List.of(sent.getLast()));
    }

    private static Run copy(Run run, String id, Long version) {
        return copy(run, id, version, run.requests());
    }

    private static Run copy(Run run, String id, Long version, List<SourceRequest> requests) {
        return Run.restore(new RunSnapshot(
                id,
                run.stage(),
                run.source(),
                run.dryRun(),
                run.launchId(),
                run.trigger(),
                run.state(),
                run.counters(),
                run.marks(),
                run.errors(),
                run.startedAt(),
                run.lastSubmittedAt(),
                run.retryAfter(),
                run.refusal(),
                run.model(),
                run.builtInRunId(),
                run.builtIn().orElse(null),
                run.cvAdvice().orElse(null),
                run.cardCheck().orElse(null),
                version,
                requests));
    }
}
