package io.github.akolpako.jobscrawler.wiring;

import io.github.akolpako.jobscrawler.application.collect.CardScreeningParts;
import io.github.akolpako.jobscrawler.application.collect.CollectJournal;
import io.github.akolpako.jobscrawler.application.collect.CollectPreparation;
import io.github.akolpako.jobscrawler.application.collect.CollectService;
import io.github.akolpako.jobscrawler.application.collect.CollectStores;
import io.github.akolpako.jobscrawler.application.collect.DuplicateRecheckService;
import io.github.akolpako.jobscrawler.application.collect.LaunchRuns;
import io.github.akolpako.jobscrawler.application.collect.Registries;
import io.github.akolpako.jobscrawler.application.collect.SourceAdapters;
import io.github.akolpako.jobscrawler.application.collect.SourceCollections;
import io.github.akolpako.jobscrawler.application.collect.SourcePacing;
import io.github.akolpako.jobscrawler.application.collect.SourceSelection;
import io.github.akolpako.jobscrawler.application.collect.SourceUsage;
import io.github.akolpako.jobscrawler.application.collect.VacancyRecheck;
import io.github.akolpako.jobscrawler.application.company.CompanyLogoService;
import io.github.akolpako.jobscrawler.application.company.CompanyRegistry;
import io.github.akolpako.jobscrawler.application.duplicate.DuplicateChecks;
import io.github.akolpako.jobscrawler.application.model.ModelAccess;
import io.github.akolpako.jobscrawler.application.place.PlaceLocator;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.EvaluationGuideQuery;
import io.github.akolpako.jobscrawler.application.port.in.place.LocateVacanciesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.place.RecognizeSpellingsUseCase;
import io.github.akolpako.jobscrawler.application.port.in.place.TownFilesUseCase;
import io.github.akolpako.jobscrawler.application.port.out.collect.CollectLock;
import io.github.akolpako.jobscrawler.application.port.out.collect.LimitResets;
import io.github.akolpako.jobscrawler.application.port.out.collect.RequestBudget;
import io.github.akolpako.jobscrawler.application.port.out.collect.SourceNames;
import io.github.akolpako.jobscrawler.application.port.out.collect.VacancySource;
import io.github.akolpako.jobscrawler.application.port.out.config.SettingsRepository;
import io.github.akolpako.jobscrawler.application.port.out.config.SourceConfigRepository;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CriteriaRepository;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.EvaluationModel;
import io.github.akolpako.jobscrawler.application.port.out.run.RunRepository;
import io.github.akolpako.jobscrawler.application.port.out.tracker.ApplicationRepository;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyRepository;
import io.github.akolpako.jobscrawler.application.shared.PipelineClock;
import java.time.Clock;
import java.util.List;
import java.util.Random;
import java.util.concurrent.Executor;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** The beans of the collection from the sources. */
@Configuration(proxyBeanMethods = false)
class CollectUseCaseConfiguration {

    @Bean
    SourceAdapters sourceAdapters(List<VacancySource> adapters) {
        return new SourceAdapters(adapters);
    }

    @Bean
    SourceNames sourceNames(SourceAdapters adapters) {
        return adapters::name;
    }

    /** {@link Random} is safe to share across the collections of all sources. */
    @Bean
    SourcePacing sourcePacing(RequestBudget budget, PipelineClock clock) {
        return new SourcePacing(budget, Thread::sleep, new Random(), clock);
    }

    @Bean
    Registries registries(CompanyRegistry companyRegistry, PlaceLocator placeLocator, DuplicateChecks duplicates) {
        return new Registries(companyRegistry, placeLocator, duplicates);
    }

    @Bean
    CollectStores collectStores(VacancyRepository vacancies, RunRepository runs, CriteriaRepository criteria) {
        return new CollectStores(vacancies, runs, criteria);
    }

    @Bean
    CardScreeningParts cardScreeningParts(
            ModelAccess models, EvaluationModel model, EvaluationGuideQuery guides, LocateVacanciesUseCase places) {
        return new CardScreeningParts(models, model, guides, places);
    }

    @Bean
    SourceCollections sourceCollections(
            CollectStores stores,
            Registries registries,
            SourcePacing pacing,
            CardScreeningParts cardParts,
            Clock clock) {
        return new SourceCollections(stores, registries, pacing, cardParts, clock);
    }

    @Bean
    VacancyRecheck vacancyRecheck(VacancyRepository vacancies) {
        return new VacancyRecheck(vacancies);
    }

    @Bean
    DuplicateRecheckService duplicateRecheckService(
            CollectLock collectLock,
            CollectJournal journal,
            SettingsRepository settings,
            DuplicateChecks checks,
            VacancyRecheck recheck) {
        return new DuplicateRecheckService(collectLock, journal, settings, checks, recheck);
    }

    @Bean
    CollectJournal collectJournal(RunRepository runs, LimitResets resets, Clock clock) {
        return new CollectJournal(runs, resets, clock);
    }

    @Bean
    SourceSelection sourceSelection(SourceConfigRepository sourceConfigs, SourceAdapters adapters) {
        return new SourceSelection(sourceConfigs, adapters);
    }

    @Bean
    LaunchRuns launchRuns(
            CollectJournal journal,
            SourceCollections collections,
            CompanyLogoService logos,
            RecognizeSpellingsUseCase spellings,
            TownFilesUseCase townFiles) {
        return new LaunchRuns(journal, collections, logos, spellings, townFiles);
    }

    @Bean
    CollectPreparation collectPreparation(
            SettingsRepository settings,
            SourceSelection selection,
            VacancyRepository vacancies,
            ApplicationRepository applications,
            LaunchRuns launchRuns) {
        return new CollectPreparation(settings, selection, vacancies, applications, launchRuns);
    }

    /** Collections run on Spring Boot's application task executor. */
    @Bean
    CollectService collectService(
            CollectLock collectLock,
            CollectJournal journal,
            CollectPreparation preparation,
            @Qualifier("applicationTaskExecutor") Executor executor,
            Clock clock) {
        return new CollectService(collectLock, journal, preparation, executor, clock);
    }

    @Bean
    SourceUsage sourceUsage(
            RunRepository runs,
            RequestBudget budget,
            LimitResets resets,
            PipelineClock clock,
            VacancyRepository vacancies) {
        return new SourceUsage(runs, budget, resets, clock, vacancies);
    }
}
