package io.github.akolpako.jobscrawler.adapter.in.startup;

import io.github.akolpako.jobscrawler.application.port.in.collect.CollectUseCase;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Fails the collect runs a stopped server left {@code running}, when no instance is collecting now. Runs first among
 * the startup tasks: the index of open runs is created after it.
 */
@Component
@Order(0)
class InterruptedRunsRecovery implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(InterruptedRunsRecovery.class);

    private final CollectUseCase collect;

    InterruptedRunsRecovery(CollectUseCase collect) {
        this.collect = collect;
    }

    @Override
    public void run(ApplicationArguments args) {
        int failed = collect.failInterruptedRuns();
        if (failed > 0) {
            log.warn("Marked {} interrupted run(s) as failed", failed);
        }
    }
}
