package io.github.akolpako.jobscrawler.adapter.in.mcp.shared;

import io.github.akolpako.jobscrawler.adapter.in.mcp.collect.CollectTools;
import io.github.akolpako.jobscrawler.adapter.in.mcp.company.CompanyReadTools;
import io.github.akolpako.jobscrawler.adapter.in.mcp.company.CompanyTools;
import io.github.akolpako.jobscrawler.adapter.in.mcp.config.TitleRulesTools;
import io.github.akolpako.jobscrawler.adapter.in.mcp.cv.CvTools;
import io.github.akolpako.jobscrawler.adapter.in.mcp.duplicate.DuplicateTools;
import io.github.akolpako.jobscrawler.adapter.in.mcp.evaluation.BatchViews;
import io.github.akolpako.jobscrawler.adapter.in.mcp.evaluation.EvaluationGuideTools;
import io.github.akolpako.jobscrawler.adapter.in.mcp.evaluation.EvaluationTools;
import io.github.akolpako.jobscrawler.adapter.in.mcp.evaluation.FilterSchemaRefusals;
import io.github.akolpako.jobscrawler.adapter.in.mcp.place.PlaceTools;
import io.github.akolpako.jobscrawler.adapter.in.mcp.proposal.RuleProposalTools;
import io.github.akolpako.jobscrawler.adapter.in.mcp.review.ReviewTools;
import io.github.akolpako.jobscrawler.adapter.in.mcp.tracker.ApplicationTools;
import io.github.akolpako.jobscrawler.adapter.in.mcp.vacancy.SearchAnswers;
import io.github.akolpako.jobscrawler.adapter.in.mcp.vacancy.VacancyReadTools;
import io.github.akolpako.jobscrawler.adapter.in.mcp.vacancy.VacancyTools;
import io.github.akolpako.jobscrawler.adapter.in.mcp.vacancy.VacancyViews;
import io.github.akolpako.jobscrawler.application.evaluation.EvaluationGuides;
import io.github.akolpako.jobscrawler.application.fake.FixedCalendar;
import io.github.akolpako.jobscrawler.application.port.in.collect.CollectUseCase;
import io.github.akolpako.jobscrawler.application.port.in.company.CompanyLogoUseCase;
import io.github.akolpako.jobscrawler.application.port.in.company.ManageCompaniesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.company.QueryCompaniesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.config.AuditTitleRulesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.config.MainLanguageQuery;
import io.github.akolpako.jobscrawler.application.port.in.cv.AdviseCvUseCase;
import io.github.akolpako.jobscrawler.application.port.in.cv.CheckCvUseCase;
import io.github.akolpako.jobscrawler.application.port.in.cv.ManageCvUseCase;
import io.github.akolpako.jobscrawler.application.port.in.cv.WriteCvAdviceUseCase;
import io.github.akolpako.jobscrawler.application.port.in.duplicate.MergeDuplicatesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.duplicate.QueryDuplicatesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.EvaluateUseCase;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.ManageCriteriaUseCase;
import io.github.akolpako.jobscrawler.application.port.in.model.RecordAgentCallUseCase;
import io.github.akolpako.jobscrawler.application.port.in.place.CountSpellingsUseCase;
import io.github.akolpako.jobscrawler.application.port.in.place.ManagePlacesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.proposal.ManageRuleProposalsUseCase;
import io.github.akolpako.jobscrawler.application.port.in.review.ReviewUseCase;
import io.github.akolpako.jobscrawler.application.port.in.run.QueryRunsUseCase;
import io.github.akolpako.jobscrawler.application.port.in.shared.PipelineCalendar;
import io.github.akolpako.jobscrawler.application.port.in.tracker.TrackApplicationsUseCase;
import io.github.akolpako.jobscrawler.application.port.in.vacancy.DecideUseCase;
import io.github.akolpako.jobscrawler.application.port.in.vacancy.QueryVacanciesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.vacancy.TranslateUseCase;
import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.springframework.ai.mcp.server.common.autoconfigure.McpServerJsonMapperAutoConfiguration;
import org.springframework.ai.mcp.server.common.autoconfigure.McpServerStatelessAutoConfiguration;
import org.springframework.ai.mcp.server.common.autoconfigure.StatelessToolCallbackConverterAutoConfiguration;
import org.springframework.ai.mcp.server.common.autoconfigure.annotations.McpServerAnnotationScannerAutoConfiguration;
import org.springframework.ai.mcp.server.common.autoconfigure.annotations.StatelessServerSpecificationFactoryAutoConfiguration;
import org.springframework.ai.mcp.server.webmvc.autoconfigure.McpServerStatelessWebMvcAutoConfiguration;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * A web slice with the MCP server of {@code application.yaml} and the tools over mocked use cases; the clock stands
 * at {@link #NOW} and the main language is {@link #LANGUAGE}. The guides of the evaluation are the real ones. The tool classes take the place of controllers in {@link WebMvcTest#controllers()}, so no REST
 * controller is loaded; the Origin filter is.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Documented
@WebMvcTest(
        controllers = {
            ToolResults.class,
            CollectTools.class,
            EvaluationTools.class,
            BatchViews.class,
            FilterSchemaRefusals.class,
            EvaluationGuideTools.class,
            VacancyTools.class,
            VacancyReadTools.class,
            SearchAnswers.class,
            VacancyViews.class,
            DuplicateTools.class,
            ReviewTools.class,
            CompanyTools.class,
            CompanyReadTools.class,
            PlaceTools.class,
            ApplicationTools.class,
            TitleRulesTools.class,
            RuleProposalTools.class,
            CvTools.class
        })
@ImportAutoConfiguration({
    McpServerJsonMapperAutoConfiguration.class,
    McpServerStatelessAutoConfiguration.class,
    McpServerStatelessWebMvcAutoConfiguration.class,
    StatelessToolCallbackConverterAutoConfiguration.class,
    McpServerAnnotationScannerAutoConfiguration.class,
    StatelessServerSpecificationFactoryAutoConfiguration.class
})
@Import(McpSliceTest.FixedCalendarConfiguration.class)
@MockitoBean(
        types = {
            CollectUseCase.class,
            QueryRunsUseCase.class,
            EvaluateUseCase.class,
            ManageCriteriaUseCase.class,
            QueryVacanciesUseCase.class,
            DecideUseCase.class,
            MergeDuplicatesUseCase.class,
            QueryDuplicatesUseCase.class,
            ReviewUseCase.class,
            QueryCompaniesUseCase.class,
            ManageCompaniesUseCase.class,
            CompanyLogoUseCase.class,
            ManagePlacesUseCase.class,
            CountSpellingsUseCase.class,
            TrackApplicationsUseCase.class,
            TranslateUseCase.class,
            AuditTitleRulesUseCase.class,
            ManageRuleProposalsUseCase.class,
            ManageCvUseCase.class,
            CheckCvUseCase.class,
            AdviseCvUseCase.class,
            WriteCvAdviceUseCase.class,
            RecordAgentCallUseCase.class
        })
public @interface McpSliceTest {

    Instant NOW = Instant.parse("2026-11-15T09:00:00Z");

    /** Not the default English, so an answer shows the language comes from the settings. */
    MainLanguage LANGUAGE = MainLanguage.DE;

    @TestConfiguration(proxyBeanMethods = false)
    class FixedCalendarConfiguration {

        @Bean
        PipelineCalendar calendar() {
            return new FixedCalendar(NOW, FixedCalendar.ZURICH);
        }

        @Bean
        Clock clock() {
            return Clock.fixed(NOW, ZoneOffset.UTC);
        }

        @Bean
        EvaluationGuides evaluationGuides() {
            return new EvaluationGuides();
        }

        @Bean
        MainLanguageQuery mainLanguage() {
            return () -> LANGUAGE;
        }
    }
}
