package io.github.akolpako.jobscrawler.application.collect;

import io.github.akolpako.jobscrawler.application.port.in.config.SourceOverview;
import io.github.akolpako.jobscrawler.application.port.out.collect.LimitResets;
import io.github.akolpako.jobscrawler.application.port.out.collect.RequestBudget;
import io.github.akolpako.jobscrawler.application.port.out.run.RunRepository;
import io.github.akolpako.jobscrawler.application.shared.PipelineClock;
import io.github.akolpako.jobscrawler.domain.config.SourceConfig;
import java.time.Instant;

/**
 * What a source has used of its limits: today's requests and the pause before its next run. A reset by hand gives
 * back today's requests and lifts the pause of the interval and the cooldown after blocks.
 */
public final class SourceUsage {

    private final RunRepository runs;
    private final RequestBudget budget;
    private final LimitResets resets;
    private final PipelineClock clock;

    public SourceUsage(RunRepository runs, RequestBudget budget, LimitResets resets, PipelineClock clock) {
        this.runs = runs;
        this.budget = budget;
        this.resets = resets;
        this.clock = clock;
    }

    public SourceOverview overview(SourceConfig config, SourceAdapters adapters) {
        Instant now = clock.now();
        return new SourceOverview(
                config,
                adapters.badge(config.id()),
                adapters.countries(config.id()),
                adapters.termsUrl(config.id()).orElse(null),
                budget.reserved(config.id(), clock.today()),
                SourceCooldown.until(runs, resets, config, now).orElse(null),
                resets.last(config.id()).orElse(null));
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
