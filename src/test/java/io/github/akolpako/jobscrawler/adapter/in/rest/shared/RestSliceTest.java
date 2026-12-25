package io.github.akolpako.jobscrawler.adapter.in.rest.shared;

import io.github.akolpako.jobscrawler.adapter.in.scheduler.ServerSchedule;
import io.github.akolpako.jobscrawler.application.fake.FakeModelSettingsRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeModelTables;
import io.github.akolpako.jobscrawler.application.fake.FakeProviderAccessRepository;
import io.github.akolpako.jobscrawler.application.model.ModelChoicesService;
import io.github.akolpako.jobscrawler.application.model.ModelSettingsService;
import io.github.akolpako.jobscrawler.application.port.in.collect.CollectUseCase;
import io.github.akolpako.jobscrawler.application.port.in.collect.RecheckDuplicatesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.company.CompanyLogoUseCase;
import io.github.akolpako.jobscrawler.application.port.in.company.ManageCompaniesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.company.QueryCompaniesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.config.AuditTitleRulesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.config.ConfigureUseCase;
import io.github.akolpako.jobscrawler.application.port.in.config.ExportConfigUseCase;
import io.github.akolpako.jobscrawler.application.port.in.config.ExportFullUseCase;
import io.github.akolpako.jobscrawler.application.port.in.config.ImportArchiveUseCase;
import io.github.akolpako.jobscrawler.application.port.in.config.MainLanguageQuery;
import io.github.akolpako.jobscrawler.application.port.in.config.RemoveSourceUseCase;
import io.github.akolpako.jobscrawler.application.port.in.config.ResetSourceLimitsUseCase;
import io.github.akolpako.jobscrawler.application.port.in.cv.AdviseCvUseCase;
import io.github.akolpako.jobscrawler.application.port.in.cv.CheckCvUseCase;
import io.github.akolpako.jobscrawler.application.port.in.cv.ManageCvUseCase;
import io.github.akolpako.jobscrawler.application.port.in.duplicate.MergeDuplicatesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.duplicate.QueryDuplicatesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.ManageCriteriaUseCase;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.QueryModelCallsUseCase;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.RunBuiltInEvaluationUseCase;
import io.github.akolpako.jobscrawler.application.port.in.model.ConfigureModelUseCase;
import io.github.akolpako.jobscrawler.application.port.in.model.ConfigurePlanUseCase;
import io.github.akolpako.jobscrawler.application.port.in.model.ManageModelKeyUseCase;
import io.github.akolpako.jobscrawler.application.port.in.model.ManageProvidersUseCase;
import io.github.akolpako.jobscrawler.application.port.in.model.ModelOptionsQuery;
import io.github.akolpako.jobscrawler.application.port.in.model.ModelUsageQuery;
import io.github.akolpako.jobscrawler.application.port.in.onboarding.OnboardUseCase;
import io.github.akolpako.jobscrawler.application.port.in.pipeline.PipelineUseCase;
import io.github.akolpako.jobscrawler.application.port.in.pipeline.StatsUseCase;
import io.github.akolpako.jobscrawler.application.port.in.place.LocateVacanciesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.place.ManagePlacesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.place.QueryPlacesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.place.SearchPlacesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.place.TownFilesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.proposal.ManageRuleProposalsUseCase;
import io.github.akolpako.jobscrawler.application.port.in.review.ReviewUseCase;
import io.github.akolpako.jobscrawler.application.port.in.run.QueryRunsUseCase;
import io.github.akolpako.jobscrawler.application.port.in.shared.PipelineCalendar;
import io.github.akolpako.jobscrawler.application.port.in.tracker.TrackApplicationsUseCase;
import io.github.akolpako.jobscrawler.application.port.in.vacancy.DecideUseCase;
import io.github.akolpako.jobscrawler.application.port.in.vacancy.QueryVacanciesUseCase;
import io.github.akolpako.jobscrawler.domain.fixture.ModelTableFixture;
import io.github.akolpako.jobscrawler.domain.model.PreferenceTables;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.Set;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/**
 * A web slice with every REST controller over mocked use cases, so all REST tests share one cached Spring context
 * instead of starting one each. A test takes the mocks with {@code @Autowired} and adds nothing to the slice: another
 * bean, mock or property starts a new context. The main language is a spy over English, the calendar a mock a test
 * stubs with {@code FixedCalendar.stub}, and the model choices are the real service over fakes.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Documented
@WebMvcTest(
        properties = {
            "jobs.web.allowed-origins=http://jobs.home.lan:8080",
            "spring.web.resources.static-locations=classpath:/ui-build/"
        })
@Import(RestSliceTest.ModelChoices.class)
@MockitoBean(
        types = {
            PipelineUseCase.class,
            StatsUseCase.class,
            QueryVacanciesUseCase.class,
            DecideUseCase.class,
            MergeDuplicatesUseCase.class,
            LocateVacanciesUseCase.class,
            AuditTitleRulesUseCase.class,
            ExportConfigUseCase.class,
            ExportFullUseCase.class,
            ConfigureUseCase.class,
            OnboardUseCase.class,
            ImportArchiveUseCase.class,
            TrackApplicationsUseCase.class,
            ResetSourceLimitsUseCase.class,
            RemoveSourceUseCase.class,
            QueryDuplicatesUseCase.class,
            RecheckDuplicatesUseCase.class,
            ReviewUseCase.class,
            ManageRuleProposalsUseCase.class,
            ConfigureModelUseCase.class,
            ConfigurePlanUseCase.class,
            ModelOptionsQuery.class,
            ModelUsageQuery.class,
            ManageModelKeyUseCase.class,
            ManageProvidersUseCase.class,
            ManageCriteriaUseCase.class,
            QueryModelCallsUseCase.class,
            RunBuiltInEvaluationUseCase.class,
            ManageCvUseCase.class,
            CheckCvUseCase.class,
            AdviseCvUseCase.class,
            QueryRunsUseCase.class,
            CollectUseCase.class,
            QueryPlacesUseCase.class,
            ManagePlacesUseCase.class,
            SearchPlacesUseCase.class,
            TownFilesUseCase.class,
            QueryCompaniesUseCase.class,
            ManageCompaniesUseCase.class,
            CompanyLogoUseCase.class,
            PipelineCalendar.class,
            ServerSchedule.class
        })
@MockitoSpyBean(types = MainLanguageQuery.class)
public @interface RestSliceTest {

    @TestConfiguration(proxyBeanMethods = false)
    class ModelChoices {

        @Bean
        FakeProviderAccessRepository keys() {
            return new FakeProviderAccessRepository();
        }

        @Bean
        ModelChoicesService choices(FakeProviderAccessRepository keys) {
            return new ModelChoicesService(
                    new ModelSettingsService(
                            new FakeModelSettingsRepository(),
                            new PreferenceTables(Set.of(ProviderKind.ANTHROPIC)),
                            new FakeModelTables(ModelTableFixture.create().build())),
                    keys,
                    new FakeModelTables(ModelTableFixture.create().build()));
        }
    }
}
