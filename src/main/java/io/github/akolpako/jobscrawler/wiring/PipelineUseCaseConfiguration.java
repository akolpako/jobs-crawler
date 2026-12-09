package io.github.akolpako.jobscrawler.wiring;

import io.github.akolpako.jobscrawler.application.collect.SourceAdapters;
import io.github.akolpako.jobscrawler.application.pipeline.ApplySummary;
import io.github.akolpako.jobscrawler.application.pipeline.CollectHistory;
import io.github.akolpako.jobscrawler.application.pipeline.CollectSummary;
import io.github.akolpako.jobscrawler.application.pipeline.EvaluateSummary;
import io.github.akolpako.jobscrawler.application.pipeline.PipelineService;
import io.github.akolpako.jobscrawler.application.pipeline.Reminders;
import io.github.akolpako.jobscrawler.application.pipeline.ReviewSummary;
import io.github.akolpako.jobscrawler.application.pipeline.StageSummaries;
import io.github.akolpako.jobscrawler.application.pipeline.StatsService;
import io.github.akolpako.jobscrawler.application.pipeline.WaitingPlaces;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.EvaluateUseCase;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.RunBuiltInEvaluationUseCase;
import io.github.akolpako.jobscrawler.application.port.out.collect.CollectLock;
import io.github.akolpako.jobscrawler.application.port.out.collect.LimitResets;
import io.github.akolpako.jobscrawler.application.port.out.config.SourceConfigRepository;
import io.github.akolpako.jobscrawler.application.port.out.cv.CvRepository;
import io.github.akolpako.jobscrawler.application.port.out.place.PlaceRepository;
import io.github.akolpako.jobscrawler.application.port.out.proposal.RuleProposalRepository;
import io.github.akolpako.jobscrawler.application.port.out.run.RunRepository;
import io.github.akolpako.jobscrawler.application.port.out.tracker.ApplicationRepository;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyTraces;
import io.github.akolpako.jobscrawler.application.shared.PipelineClock;
import io.github.akolpako.jobscrawler.application.tracker.ApplicationTally;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** The beans of the stage strip and the statistics. */
@Configuration(proxyBeanMethods = false)
class PipelineUseCaseConfiguration {

    @Bean
    CollectHistory collectHistory(RunRepository runs, LimitResets resets) {
        return new CollectHistory(runs, resets);
    }

    @Bean
    CollectSummary collectSummary(
            CollectHistory history,
            SourceConfigRepository sources,
            CollectLock collectLock,
            SourceAdapters adapters,
            PipelineClock clock) {
        return new CollectSummary(history, sources, collectLock, adapters, clock);
    }

    @Bean
    EvaluateSummary evaluateSummary(
            RunRepository runs, EvaluateUseCase evaluation, RunBuiltInEvaluationUseCase builtIn) {
        return new EvaluateSummary(runs, evaluation, builtIn);
    }

    @Bean
    ApplySummary applySummary(ApplicationTally applications, CvRepository cvs, Clock clock) {
        return new ApplySummary(applications, cvs, clock);
    }

    @Bean
    Reminders reminders(PlaceRepository places, RuleProposalRepository proposals) {
        return new Reminders(new WaitingPlaces(places), proposals);
    }

    @Bean
    ReviewSummary reviewSummary(VacancyTraces traces) {
        return new ReviewSummary(traces);
    }

    @Bean
    StageSummaries stageSummaries(
            CollectSummary collect, EvaluateSummary evaluate, ReviewSummary review, ApplySummary apply) {
        return new StageSummaries(collect, evaluate, review, apply);
    }

    @Bean
    PipelineService pipelineService(VacancyTraces traces, StageSummaries stages, Reminders reminders) {
        return new PipelineService(traces, stages, reminders);
    }

    @Bean
    StatsService statsService(VacancyTraces traces, ApplicationRepository applications, PipelineClock clock) {
        return new StatsService(traces, applications, clock);
    }
}
