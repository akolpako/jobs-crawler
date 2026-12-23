package io.github.akolpako.jobscrawler.application.pipeline;

import io.github.akolpako.jobscrawler.application.collect.SourceAdapters;
import io.github.akolpako.jobscrawler.application.collect.SourceCooldown;
import io.github.akolpako.jobscrawler.application.port.in.pipeline.Pipeline;
import io.github.akolpako.jobscrawler.application.port.in.pipeline.Pipeline.Attention;
import io.github.akolpako.jobscrawler.application.port.in.pipeline.Pipeline.BudgetSpent;
import io.github.akolpako.jobscrawler.application.port.in.pipeline.Pipeline.CollectingSource;
import io.github.akolpako.jobscrawler.application.port.in.pipeline.Pipeline.RunFailed;
import io.github.akolpako.jobscrawler.application.port.in.pipeline.Pipeline.SourceBlocked;
import io.github.akolpako.jobscrawler.application.port.in.pipeline.Pipeline.SourceEmpty;
import io.github.akolpako.jobscrawler.application.port.out.collect.CollectLock;
import io.github.akolpako.jobscrawler.application.port.out.collect.LimitResets;
import io.github.akolpako.jobscrawler.application.port.out.collect.SourceBadge;
import io.github.akolpako.jobscrawler.application.port.out.config.SourceConfigRepository;
import io.github.akolpako.jobscrawler.application.port.out.run.RunRepository;
import io.github.akolpako.jobscrawler.application.shared.PipelineClock;
import io.github.akolpako.jobscrawler.domain.config.SourceConfig;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria.HardRule;
import io.github.akolpako.jobscrawler.domain.run.BlockStreak;
import io.github.akolpako.jobscrawler.domain.run.Run;
import io.github.akolpako.jobscrawler.domain.run.RunMark;
import io.github.akolpako.jobscrawler.domain.run.RunStage;
import io.github.akolpako.jobscrawler.domain.run.RunStatus;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * The collect stage of the pipeline. A collection runs while the lock is held and collect runs are open. Problems
 * are those of the last run that sent requests to each enabled source; a spent budget counts only on the day it ran
 * out, as the budget is daily, and only until the source's limits are reset by hand.
 */
public final class CollectSummary {

    private final RunRepository runs;
    private final LimitResets resets;
    private final SourceConfigRepository sources;
    private final CollectLock collectLock;
    private final SourceAdapters adapters;
    private final PipelineClock clock;

    public CollectSummary(
            CollectHistory history,
            SourceConfigRepository sources,
            CollectLock collectLock,
            SourceAdapters adapters,
            PipelineClock clock) {
        this.runs = history.runs();
        this.resets = history.resets();
        this.sources = sources;
        this.collectLock = collectLock;
        this.adapters = adapters;
        this.clock = clock;
    }

    Pipeline.Collect summarize(
            Map<List<String>, Integer> filteredByRules,
            Map<VacancyStatus, Integer> byStatus,
            List<Attention> attention) {
        ZoneId zone = clock.zone();
        LocalDate today = LocalDate.ofInstant(clock.now(), zone);
        List<Run> running = running();
        List<CollectingSource> collecting = collecting(running);
        boolean problem = false;
        for (SourceConfig config : sources.findAll()) {
            if (!config.enabled()) {
                continue;
            }
            Optional<Run> last = runs.findLastAttempt(config.id());
            if (last.isPresent() && problem(last.get(), config.id(), today, zone, attention)) {
                problem = true;
            }
        }
        int companyBlocked = filteredByRules.getOrDefault(List.of(HardRule.COMPANY_BLOCKED), 0);
        Instant lastRunAt =
                runs.findLatest(RunStage.COLLECT).map(Run::startedAt).orElse(null);
        return new Pipeline.Collect(
                !collecting.isEmpty(),
                running.stream()
                        .map(Run::launchId)
                        .filter(Objects::nonNull)
                        .findFirst()
                        .orElse(null),
                !running.isEmpty() && running.stream().allMatch(Run::stopRequested),
                collecting,
                problem,
                byStatus.getOrDefault(VacancyStatus.DISCOVERED, 0),
                lastRunAt,
                byStatus.getOrDefault(VacancyStatus.TITLE_REJECTED, 0),
                companyBlocked,
                byStatus.getOrDefault(VacancyStatus.MERGED, 0));
    }

    private List<Run> running() {
        if (!collectLock.held()) {
            return List.of();
        }
        return runs.findByStatus(RunStatus.RUNNING).stream()
                .filter(run -> run.stage() == RunStage.COLLECT)
                .toList();
    }

    private List<CollectingSource> collecting(List<Run> running) {
        return running.stream()
                .map(Run::source)
                .filter(Objects::nonNull)
                .distinct()
                .map(source -> new CollectingSource(source, adapters.badge(source)))
                .toList();
    }

    /** Adds what is wrong with the source's last run; a run still going is not a problem yet. */
    private boolean problem(Run run, String source, LocalDate today, ZoneId zone, List<Attention> attention) {
        if (run.status() == RunStatus.RUNNING) {
            return false;
        }
        String id = Objects.requireNonNull(run.id(), "stored run has no id");
        String name = name(source);
        boolean problem = false;
        Optional<BlockStreak> blocks =
                run.marks().contains(RunMark.BLOCKED) ? SourceCooldown.blocks(runs, resets, source) : Optional.empty();
        if (blocks.isPresent()) {
            BlockStreak streak = blocks.get();
            attention.add(new SourceBlocked(source, name, id, run.startedAt(), streak.inARow(), streak.until()));
            problem = true;
        }
        if (run.marks().contains(RunMark.EMPTY)) {
            attention.add(new SourceEmpty(source, name, id, run.startedAt()));
            problem = true;
        }
        Instant finishedAt = run.finishedAt().orElse(run.startedAt());
        if (run.marks().contains(RunMark.BUDGET)
                && LocalDate.ofInstant(finishedAt, zone).equals(today)
                && !resetAfter(source, finishedAt)) {
            attention.add(new BudgetSpent(source, name, id, run.startedAt()));
            problem = true;
        }
        if (run.status() == RunStatus.FAILED) {
            attention.add(RunFailed.of(run));
            problem = true;
        }
        return problem;
    }

    private boolean resetAfter(String source, Instant at) {
        return resets.last(source).filter(reset -> reset.isAfter(at)).isPresent();
    }

    private String name(String source) {
        SourceBadge badge = adapters.badge(source);
        return badge == null ? source : badge.name();
    }
}
