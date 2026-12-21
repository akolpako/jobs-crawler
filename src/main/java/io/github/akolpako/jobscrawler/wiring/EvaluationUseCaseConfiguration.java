package io.github.akolpako.jobscrawler.wiring;

import io.github.akolpako.jobscrawler.application.company.CompanyFacts;
import io.github.akolpako.jobscrawler.application.evaluation.BuiltInEvaluationService;
import io.github.akolpako.jobscrawler.application.evaluation.BuiltInJournal;
import io.github.akolpako.jobscrawler.application.evaluation.BuiltInSteps;
import io.github.akolpako.jobscrawler.application.evaluation.CriteriaService;
import io.github.akolpako.jobscrawler.application.evaluation.EvaluationGuides;
import io.github.akolpako.jobscrawler.application.evaluation.EvaluationService;
import io.github.akolpako.jobscrawler.application.evaluation.EvaluationStores;
import io.github.akolpako.jobscrawler.application.evaluation.StepSaving;
import io.github.akolpako.jobscrawler.application.evaluation.StepStores;
import io.github.akolpako.jobscrawler.application.evaluation.WaitingWork;
import io.github.akolpako.jobscrawler.application.evaluation.calls.ModelCallQueryService;
import io.github.akolpako.jobscrawler.application.model.ModelAccess;
import io.github.akolpako.jobscrawler.application.place.SpellingQueue;
import io.github.akolpako.jobscrawler.application.port.in.company.ManageCompaniesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.EvaluateUseCase;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.EvaluationGuideQuery;
import io.github.akolpako.jobscrawler.application.port.in.place.LocateVacanciesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.shared.PipelineCalendar;
import io.github.akolpako.jobscrawler.application.port.in.vacancy.TranslateUseCase;
import io.github.akolpako.jobscrawler.application.port.out.config.SettingsRepository;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CriteriaRepository;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.EvaluateLock;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.EvaluationModel;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelCallJournal;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.RefusalResets;
import io.github.akolpako.jobscrawler.application.port.out.run.RunRepository;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyRepository;
import io.github.akolpako.jobscrawler.application.shared.PipelineClock;
import java.time.Clock;
import java.util.concurrent.Executor;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** The beans of the evaluation and its criteria. */
@Configuration(proxyBeanMethods = false)
class EvaluationUseCaseConfiguration {

    @Bean
    EvaluationStores evaluationStores(VacancyRepository vacancies, CriteriaRepository criteria, RunRepository runs) {
        return new EvaluationStores(vacancies, criteria, runs);
    }

    @Bean
    EvaluationService evaluationService(
            EvaluationStores stores,
            CompanyFacts companyFacts,
            SpellingQueue spellings,
            LocateVacanciesUseCase cities,
            Clock clock) {
        return new EvaluationService(stores, companyFacts, spellings, cities, clock);
    }

    @Bean
    CriteriaService criteriaService(
            CriteriaRepository criteria,
            SettingsRepository settings,
            VacancyRepository vacancies,
            PipelineClock clock) {
        return new CriteriaService(criteria, settings, vacancies, clock);
    }

    @Bean
    EvaluationGuides evaluationGuides() {
        return new EvaluationGuides();
    }

    @Bean
    BuiltInJournal builtInJournal(RunRepository runs, RefusalResets resets, Clock clock, ModelCallJournal calls) {
        return new BuiltInJournal(runs, resets, clock, calls);
    }

    @Bean
    ModelCallQueryService modelCallQueryService(RunRepository runs, ModelCallJournal calls, Clock clock) {
        return new ModelCallQueryService(runs, calls, clock);
    }

    @Bean
    WaitingWork waitingWork(EvaluateUseCase evaluation, SpellingQueue spellings) {
        return new WaitingWork(evaluation, spellings);
    }

    @Bean
    StepStores stepStores(
            CriteriaRepository criteria,
            SettingsRepository settings,
            VacancyRepository vacancies,
            PipelineCalendar calendar) {
        return new StepStores(criteria, settings, vacancies, calendar);
    }

    @Bean
    BuiltInSteps builtInSteps(
            WaitingWork waiting,
            EvaluationModel model,
            EvaluationGuideQuery guides,
            StepSaving saving,
            StepStores stores) {
        return new BuiltInSteps(waiting, model, guides, saving, stores);
    }

    @Bean
    StepSaving stepSaving(ManageCompaniesUseCase companies, TranslateUseCase translations) {
        return new StepSaving(companies, translations);
    }

    /** Runs go on Spring Boot's application task executor, as collections do. */
    @Bean
    BuiltInEvaluationService builtInEvaluationService(
            ModelAccess models,
            BuiltInSteps steps,
            EvaluateLock lock,
            BuiltInJournal journal,
            @Qualifier("applicationTaskExecutor") Executor executor) {
        return new BuiltInEvaluationService(models, steps, lock, journal, executor);
    }
}
