package io.github.akolpako.jobscrawler.application.fake;

import io.github.akolpako.jobscrawler.application.port.out.run.RunRepository;
import io.github.akolpako.jobscrawler.application.port.out.shared.Paging;
import io.github.akolpako.jobscrawler.application.port.out.shared.ResultPage;
import io.github.akolpako.jobscrawler.domain.run.Run;
import io.github.akolpako.jobscrawler.domain.run.RunStage;
import io.github.akolpako.jobscrawler.domain.run.RunStatus;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

public abstract class ForwardingRunRepository implements RunRepository {

    private final RunRepository delegate;

    protected ForwardingRunRepository(RunRepository delegate) {
        this.delegate = delegate;
    }

    @Override
    public Run insert(Run run) {
        return delegate.insert(run);
    }

    @Override
    public Run update(Run run) {
        return delegate.update(run);
    }

    @Override
    public Optional<Run> findById(String id) {
        return delegate.findById(id);
    }

    @Override
    public List<Run> findByStatus(RunStatus status) {
        return delegate.findByStatus(status);
    }

    @Override
    public Optional<Run> findLatest(RunStage stage) {
        return delegate.findLatest(stage);
    }

    @Override
    public Optional<Run> findLatest(RunStage stage, String source) {
        return delegate.findLatest(stage, source);
    }

    @Override
    public ResultPage<Run> findRecent(Paging paging) {
        return delegate.findRecent(paging);
    }

    @Override
    public Optional<Run> findLastAttempt(String source) {
        return delegate.findLastAttempt(source);
    }

    @Override
    public List<Run> findRecentAttempts(String source, int limit) {
        return delegate.findRecentAttempts(source, limit);
    }

    @Override
    public List<Run> findRecentSearched(String source, int limit) {
        return delegate.findRecentSearched(source, limit);
    }

    @Override
    public List<Instant> findSearchedSince(String source, Instant after) {
        return delegate.findSearchedSince(source, after);
    }

    @Override
    public Optional<Run> findLatestCollected() {
        return delegate.findLatestCollected();
    }

    @Override
    public Optional<Run> findLatestSubmitted(RunStage stage) {
        return delegate.findLatestSubmitted(stage);
    }

    @Override
    public List<Run> findStartedSince(RunStage stage, Instant since) {
        return delegate.findStartedSince(stage, since);
    }

    @Override
    public ResultPage<Run> findRecent(RunStage stage, Paging paging) {
        return delegate.findRecent(stage, paging);
    }

    @Override
    public ResultPage<List<Run>> findLaunches(Paging paging) {
        return delegate.findLaunches(paging);
    }

    @Override
    public List<Run> findLaunch(String launchId) {
        return delegate.findLaunch(launchId);
    }

    @Override
    public boolean isStopRequested(String id) {
        return delegate.isStopRequested(id);
    }
}
