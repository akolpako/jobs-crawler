package io.github.akolpako.jobscrawler;

import io.github.akolpako.jobscrawler.adapter.in.scheduler.ServerSchedule;
import io.github.akolpako.jobscrawler.application.fake.E2eModelClient;
import io.github.akolpako.jobscrawler.application.fake.FakeVacancySource;
import io.github.akolpako.jobscrawler.application.port.in.config.ConfigureUseCase;
import io.github.akolpako.jobscrawler.application.port.in.place.ManagePlacesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.place.TownFilesUseCase;
import io.github.akolpako.jobscrawler.application.port.out.collect.RequestBudget;
import io.github.akolpako.jobscrawler.application.port.out.collect.VacancySource;
import io.github.akolpako.jobscrawler.application.port.out.company.CompanyRepository;
import io.github.akolpako.jobscrawler.application.port.out.config.SourceConfigRepository;
import io.github.akolpako.jobscrawler.application.port.out.duplicate.DuplicateDecisionRepository;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CriteriaRepository;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelCallJournal;
import io.github.akolpako.jobscrawler.application.port.out.place.PlaceRepository;
import io.github.akolpako.jobscrawler.application.port.out.place.TownRepository;
import io.github.akolpako.jobscrawler.application.port.out.proposal.RuleProposalRepository;
import io.github.akolpako.jobscrawler.application.port.out.run.RunRepository;
import io.github.akolpako.jobscrawler.application.port.out.tracker.ApplicationRepository;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyRepository;
import io.github.akolpako.jobscrawler.domain.place.Cities;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ProxySelector;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.data.mongodb.core.MongoOperations;
import org.springframework.web.servlet.function.RouterFunction;
import org.springframework.web.servlet.function.RouterFunctions;
import org.springframework.web.servlet.function.ServerResponse;

/**
 * The server of the end-to-end tests of the UI ({@code ui/e2e}, {@code npm run e2e:docker}): the application with
 * the example preset and {@link E2eData}, on the MongoDB server of the e2e containers or on the embedded one.
 * {@code POST /e2e/reset} restores the data before each test, {@code POST /e2e/reset-empty} empties the database as
 * on a new installation without a preset; {@code POST /e2e/proposals}, {@code POST /e2e/runs},
 * {@code POST /e2e/waiting-run}, {@code POST /e2e/agent-runs}, {@code POST /e2e/filter-batch} and {@code POST /e2e/skipped}, {@code POST /e2e/skipped-journal} add what only some tests need, and
 * {@code POST /e2e/readme} loads {@link ReadmeData}, which only the pictures of the README show. Started in a container
 * by {@link E2eWorkers}; never part of the built jar.
 *
 * <p>The server reaches nothing outside the machine, whatever flags it is started with: the sources can be
 * switched on from the UI, and a collection would otherwise go to a job site. Every connection to a host other
 * than the loopback goes to {@link #DEAD_END}, where nothing listens ({@link LoopbackOnlyProxySelector}).
 */
public final class E2eServer {

    /** The discard port of the loopback: a connection there is refused. */
    static final InetSocketAddress DEAD_END = new InetSocketAddress(InetAddress.getLoopbackAddress(), 9);

    private E2eServer() {}

    public static void main(String[] args) {
        start(DEAD_END, args);
    }

    /** On the embedded MongoDB. */
    static ConfigurableApplicationContext start(InetSocketAddress deadEnd, String... args) {
        // Started before the block: on a fresh machine it downloads the MongoDB binaries.
        EmbeddedMongo.connectionString();
        return run(deadEnd, EmbeddedConfig.class, args);
    }

    /** On the MongoDB server of {@code spring.mongodb.uri} among the arguments: the server of the e2e containers. */
    static ConfigurableApplicationContext startOnMongo(InetSocketAddress deadEnd, String... args) {
        return run(deadEnd, Config.class, args);
    }

    private static ConfigurableApplicationContext run(
            InetSocketAddress deadEnd, Class<?> configuration, String... args) {
        ProxySelector.setDefault(new LoopbackOnlyProxySelector(deadEnd));
        SpringApplication application = new SpringApplication(JobsCrawlerApplication.class, configuration);
        return application.run(args);
    }

    @TestConfiguration(proxyBeanMethods = false)
    @Import({Config.class, EmbeddedMongoConfiguration.class})
    static class EmbeddedConfig {}

    @TestConfiguration(proxyBeanMethods = false)
    static class Config {

        @Bean
        E2eData e2eData(
                MongoOperations mongo,
                VacancyRepository vacancies,
                CompanyRepository companies,
                SourceConfigRepository sources,
                PlaceRepository places,
                TownRepository towns,
                TownFilesUseCase townFiles,
                ManagePlacesUseCase markPlaces,
                DuplicateDecisionRepository decisions,
                ConfigureUseCase configure) {
            // The cities of the world are read on first use, a few seconds: before the first test, not in it.
            Cities.named("CH", "zug");
            return new E2eData(
                    mongo,
                    vacancies,
                    companies,
                    sources,
                    new E2eData.Places(places, towns, townFiles),
                    markPlaces,
                    decisions,
                    configure);
        }

        /**
         * A made-up site that only Onboarding shows: it declares the page of its terms, which no real adapter does
         * yet. Its config is kept out of the preset's sources (see {@link E2eData}), so the other screens stay as
         * they were.
         */
        @Bean
        VacancySource e2eTermsSite() {
            return new FakeVacancySource(E2eData.TERMS_SITE).withTermsUrl("https://www.example.com/terms");
        }

        @Bean
        E2eProposals e2eProposals(RuleProposalRepository proposals) {
            return new E2eProposals(proposals);
        }

        @Bean
        E2eFilterBatch e2eFilterBatch(VacancyRepository vacancies, CompanyRepository companies) {
            return new E2eFilterBatch(vacancies, companies);
        }

        /**
         * Takes the place of the providers' clients, so neither a check of a key nor a call of the built-in evaluation
         * leaves the machine.
         */
        @Bean
        @Primary
        E2eModelClient e2eModelClient() {
            return new E2eModelClient();
        }

        /**
         * The server runs without the schedule, as every test does, but says it has one: the screens show the usual
         * case. An e2e test of the other case changes the answer of {@code /api/settings} in the browser.
         */
        @Bean
        @Primary
        ServerSchedule e2eServerSchedule() {
            return () -> true;
        }

        @Bean
        E2eRuns e2eRuns(RunRepository runs) {
            return new E2eRuns(runs);
        }

        @Bean
        ReadmeData readmeData(
                E2eData data,
                ManagePlacesUseCase places,
                MongoOperations mongo,
                VacancyRepository vacancies,
                CompanyRepository companies,
                ApplicationRepository applications,
                SourceConfigRepository sources,
                PlaceRepository aliases,
                RunRepository runs,
                RequestBudget budget) {
            return new ReadmeData(
                    data,
                    mongo,
                    new ReadmeData.Stores(vacancies, companies, applications, sources, runs, budget),
                    new ReadmeData.Places(aliases, places));
        }

        @Bean
        E2eSkipped e2eSkipped(
                E2eFilterBatch filterBatch,
                VacancyRepository vacancies,
                CriteriaRepository criteria,
                RunRepository runs,
                ModelCallJournal journal) {
            return new E2eSkipped(filterBatch, vacancies, criteria, runs, journal);
        }

        @Bean
        RouterFunction<ServerResponse> e2eReset(
                E2eData data,
                ReadmeData readme,
                E2eProposals proposals,
                E2eRuns runs,
                E2eFilterBatch filterBatch,
                E2eSkipped skipped) {
            return RouterFunctions.route()
                    .POST("/e2e/reset", request -> {
                        data.reset();
                        return ServerResponse.noContent().build();
                    })
                    .POST("/e2e/reset-empty", request -> {
                        data.resetEmpty();
                        return ServerResponse.noContent().build();
                    })
                    .POST("/e2e/readme", request -> {
                        readme.reset();
                        return ServerResponse.noContent().build();
                    })
                    .POST("/e2e/proposals", request -> {
                        proposals.seed();
                        return ServerResponse.noContent().build();
                    })
                    .POST("/e2e/brief-sources", request -> {
                        data.addBriefSources();
                        return ServerResponse.noContent().build();
                    })
                    .POST("/e2e/brief-suggestions", request -> {
                        data.addBriefSuggestions();
                        return ServerResponse.noContent().build();
                    })
                    .POST("/e2e/filter-batch", request -> {
                        filterBatch.seed();
                        return ServerResponse.noContent().build();
                    })
                    .POST("/e2e/skipped", request -> {
                        skipped.seed();
                        return ServerResponse.noContent().build();
                    })
                    .POST("/e2e/skipped-journal", request -> {
                        skipped.seedWithJournal();
                        return ServerResponse.noContent().build();
                    })
                    .POST("/e2e/runs", request -> {
                        runs.seed();
                        return ServerResponse.noContent().build();
                    })
                    .POST("/e2e/agent-runs", request -> {
                        runs.seedAgent();
                        return ServerResponse.noContent().build();
                    })
                    .POST("/e2e/waiting-run", request -> {
                        runs.seedWaiting();
                        return ServerResponse.noContent().build();
                    })
                    .build();
        }
    }
}
