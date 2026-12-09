package io.github.akolpako.jobscrawler.wiring;

import io.github.akolpako.jobscrawler.application.cv.CvAdviceJournal;
import io.github.akolpako.jobscrawler.application.cv.CvAdviceParts;
import io.github.akolpako.jobscrawler.application.cv.CvAdviceService;
import io.github.akolpako.jobscrawler.application.cv.CvAdviceStores;
import io.github.akolpako.jobscrawler.application.cv.CvAgentAdviceService;
import io.github.akolpako.jobscrawler.application.cv.CvCheckService;
import io.github.akolpako.jobscrawler.application.cv.CvGuides;
import io.github.akolpako.jobscrawler.application.cv.CvService;
import io.github.akolpako.jobscrawler.application.cv.CvStorage;
import io.github.akolpako.jobscrawler.application.model.ModelAccess;
import io.github.akolpako.jobscrawler.application.port.in.cv.AdviseCvUseCase;
import io.github.akolpako.jobscrawler.application.port.out.config.SettingsRepository;
import io.github.akolpako.jobscrawler.application.port.out.cv.CvAdviceLock;
import io.github.akolpako.jobscrawler.application.port.out.cv.CvAdviceModel;
import io.github.akolpako.jobscrawler.application.port.out.cv.CvDictionaries;
import io.github.akolpako.jobscrawler.application.port.out.cv.CvFileStore;
import io.github.akolpako.jobscrawler.application.port.out.cv.CvFitRepository;
import io.github.akolpako.jobscrawler.application.port.out.cv.CvReader;
import io.github.akolpako.jobscrawler.application.port.out.cv.CvRepository;
import io.github.akolpako.jobscrawler.application.port.out.run.RunRepository;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyRepository;
import io.github.akolpako.jobscrawler.domain.cv.CvChecks;
import java.time.Clock;
import java.util.concurrent.Executor;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** The beans of the CV the user uploads and the recommendations on it. */
@Configuration(proxyBeanMethods = false)
class CvUseCaseConfiguration {

    @Bean
    CvChecks cvChecks(CvDictionaries dictionaries) {
        return new CvChecks(dictionaries.sections());
    }

    @Bean
    CvStorage cvStorage(CvRepository records, CvFileStore files, CvFitRepository fits) {
        return new CvStorage(records, files, fits);
    }

    @Bean
    CvService cvService(CvStorage storage, CvReader reader, AdviseCvUseCase advice, Clock clock) {
        return new CvService(storage, reader, advice, clock);
    }

    @Bean
    CvCheckService cvCheckService(
            CvChecks checks, CvRepository records, VacancyRepository vacancies, CvFitRepository fits) {
        return new CvCheckService(checks, records, vacancies, fits);
    }

    @Bean
    CvGuides cvGuides() {
        return new CvGuides();
    }

    @Bean
    CvAdviceJournal cvAdviceJournal(RunRepository runs, Clock clock) {
        return new CvAdviceJournal(runs, clock);
    }

    @Bean
    CvAdviceParts cvAdviceParts(ModelAccess models, CvAdviceModel model, CvGuides guides, CvChecks checks) {
        return new CvAdviceParts(models, model, guides, checks);
    }

    @Bean
    CvAdviceStores cvAdviceStores(
            CvRepository records, CvFitRepository fits, VacancyRepository vacancies, SettingsRepository settings) {
        return new CvAdviceStores(records, fits, vacancies, settings);
    }

    /** Calls go on Spring Boot's application task executor, as runs of the evaluation do. */
    @Bean
    CvAdviceService cvAdviceService(
            CvAdviceParts parts,
            CvAdviceStores stores,
            CvAdviceJournal journal,
            CvAdviceLock lock,
            @Qualifier("applicationTaskExecutor") Executor executor) {
        return new CvAdviceService(parts, stores, journal, lock, executor);
    }

    @Bean
    CvAgentAdviceService cvAgentAdviceService(CvAdviceStores stores, CvGuides guides, Clock clock) {
        return new CvAgentAdviceService(stores, guides, clock);
    }
}
