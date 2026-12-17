package io.github.akolpako.jobscrawler.application.collect;

import io.github.akolpako.jobscrawler.application.port.in.config.SourceOverview;
import io.github.akolpako.jobscrawler.application.port.out.collect.LimitResets;
import io.github.akolpako.jobscrawler.application.port.out.collect.RequestBudget;
import io.github.akolpako.jobscrawler.application.port.out.run.RunRepository;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyRepository;
import io.github.akolpako.jobscrawler.application.shared.PipelineClock;
import io.github.akolpako.jobscrawler.domain.config.SourceConfig;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * What a source has used of its limits (today's requests and the pause before its next run) and how many texts wait
 * for it. A reset by hand gives back today's requests and lifts the pause of the interval and the cooldown after
 * blocks.
 */
public final class SourceUsage {

    private final RunRepository runs;
    private final RequestBudget budget;
    private final LimitResets resets;
    private final PipelineClock clock;
    private final VacancyRepository vacancies;

    public SourceUsage(
            RunRepository runs,
            RequestBudget budget,
            LimitResets resets,
            PipelineClock clock,
            VacancyRepository vacancies) {
        this.runs = runs;
        this.budget = budget;
        this.resets = resets;
        this.clock = clock;
        this.vacancies = vacancies;
    }

    public SourceOverview overview(SourceConfig config, SourceAdapters adapters) {
        return overviews(List.of(config), adapters).getFirst();
    }

    /** As {@link #overview}, with the waiting texts of all the sources counted by one query. */
    public List<SourceOverview> overviews(List<SourceConfig> configs, SourceAdapters adapters) {
        Map<String, Long> waiting = vacancies.countBySource(VacancyStatus.DISCOVERED);
        return configs.stream()
                .map(config -> overview(config, adapters, waiting.getOrDefault(config.id(), 0L)))
                .toList();
    }

    private SourceOverview overview(SourceConfig config, SourceAdapters adapters, long textsWaiting) {
        Instant now = clock.now();
        return new SourceOverview(
                config,
                adapters.badge(config.id()),
                adapters.countries(config.id()),
                adapters.termsUrl(config.id()).orElse(null),
                budget.reserved(config.id(), clock.today()),
                SourceCooldown.until(runs, resets, config, now).orElse(null),
                resets.last(config.id()).orElse(null),
                textsWaiting);
    }

    /**
     * Resets the limits of the source now: today's requests go back to 0 and the interval and the blocks in a row count
     * only from the next attempt. Call it with the collect lock held, so that no run spends requests it reserved before.
     * The budget is cleared first: a failure between the two writes is mended by a second reset, both being idempotent.
     */
    public void reset(String source) {
        budget.clear(source, clock.today());
        resets.record(source, clock.now());
    }
}
