package io.github.akolpako.jobscrawler;

import io.github.akolpako.jobscrawler.application.company.CompanyFacts;
import io.github.akolpako.jobscrawler.application.evaluation.BuiltInEvaluationService;
import io.github.akolpako.jobscrawler.application.evaluation.BuiltInJournal;
import io.github.akolpako.jobscrawler.application.evaluation.CriteriaService;
import io.github.akolpako.jobscrawler.application.evaluation.EvaluationGuides;
import io.github.akolpako.jobscrawler.application.evaluation.EvaluationService;
import io.github.akolpako.jobscrawler.application.evaluation.EvaluationStores;
import io.github.akolpako.jobscrawler.application.evaluation.ModelAccess;
import io.github.akolpako.jobscrawler.application.evaluation.WaitingWork;
import io.github.akolpako.jobscrawler.application.model.ModelKeyService;
import io.github.akolpako.jobscrawler.application.place.SpellingQueue;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.EvaluateUseCase;
import io.github.akolpako.jobscrawler.application.port.out.config.SettingsRepository;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CriteriaRepository;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.EvaluateLock;
import io.github.akolpako.jobscrawler.application.port.out.model.ModelKeyRepository;
import io.github.akolpako.jobscrawler.application.port.out.model.ModelSettingsRepository;
import io.github.akolpako.jobscrawler.application.port.out.model.ModelTables;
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
            EvaluationStores stores, CompanyFacts companyFacts, SpellingQueue spellings, Clock clock) {
        return new EvaluationService(stores, companyFacts, spellings, clock);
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
    BuiltInJournal builtInJournal(RunRepository runs, Clock clock) {
        return new BuiltInJournal(runs, clock);
    }

    @Bean
    ModelAccess modelAccess(
            ModelSettingsRepository settings, ModelKeyRepository keys, ModelTables tables, ModelKeyService keyModels) {
        return new ModelAccess(settings, keys, tables, keyModels);
    }

    @Bean
    WaitingWork waitingWork(EvaluateUseCase evaluation, SpellingQueue spellings) {
        return new WaitingWork(evaluation, spellings);
    }

    /** Runs go on Spring Boot's application task executor, as collections do. */
    @Bean
    BuiltInEvaluationService builtInEvaluationService(
            ModelAccess models,
            WaitingWork waiting,
            EvaluateLock lock,
            BuiltInJournal journal,
            @Qualifier("applicationTaskExecutor") Executor executor) {
        return new BuiltInEvaluationService(models, waiting, lock, journal, executor);
    }
}
