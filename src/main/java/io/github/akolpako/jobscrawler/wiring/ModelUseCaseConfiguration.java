package io.github.akolpako.jobscrawler.wiring;

import io.github.akolpako.jobscrawler.application.model.AgentCallService;
import io.github.akolpako.jobscrawler.application.model.ModelAccess;
import io.github.akolpako.jobscrawler.application.model.ModelOptionsService;
import io.github.akolpako.jobscrawler.application.model.ModelPlanService;
import io.github.akolpako.jobscrawler.application.model.ModelUsageService;
import io.github.akolpako.jobscrawler.application.model.ProviderCheckService;
import io.github.akolpako.jobscrawler.application.model.ProviderService;
import io.github.akolpako.jobscrawler.application.model.UnknownModelsLine;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.EvaluationModel;
import io.github.akolpako.jobscrawler.application.port.out.model.AgentActivity;
import io.github.akolpako.jobscrawler.application.port.out.model.ModelCatalog;
import io.github.akolpako.jobscrawler.application.port.out.model.ModelSettingsRepository;
import io.github.akolpako.jobscrawler.application.port.out.model.ModelTables;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderAccessRepository;
import io.github.akolpako.jobscrawler.application.port.out.run.RunRepository;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** The beans of the AI settings and the keys of the model providers. */
@Configuration(proxyBeanMethods = false)
class ModelUseCaseConfiguration {

    @Bean
    ModelPlanService modelPlanService(
            ModelSettingsRepository settings,
            ProviderAccessRepository keys,
            ModelTables tables,
            EvaluationModel providers) {
        return new ModelPlanService(settings, keys, tables, providers);
    }

    @Bean
    ModelOptionsService modelOptionsService(
            ProviderAccessRepository keys, ModelTables tables, EvaluationModel providers, AgentActivity activity) {
        return new ModelOptionsService(keys, tables, providers, activity);
    }

    @Bean
    AgentCallService agentCallService(AgentActivity activity, Clock clock) {
        return new AgentCallService(activity, clock);
    }

    @Bean
    ProviderCheckService providerCheckService(
            ProviderAccessRepository keys,
            ModelSettingsRepository settings,
            ModelCatalog catalog,
            ModelTables tables,
            Clock clock) {
        return new ProviderCheckService(keys, settings, catalog, new UnknownModelsLine(tables), clock);
    }

    @Bean
    ProviderService providerService(
            ProviderCheckService checks,
            ModelOptionsService options,
            ModelSettingsRepository settings,
            ProviderAccessRepository keys) {
        return new ProviderService(checks, options, settings, keys);
    }

    @Bean
    ModelAccess modelAccess(
            ModelSettingsRepository settings,
            ProviderAccessRepository keys,
            ModelTables tables,
            ProviderCheckService checks) {
        return new ModelAccess(settings, keys, tables, checks);
    }

    @Bean
    ModelUsageService modelUsageService(RunRepository runs, Clock clock) {
        return new ModelUsageService(runs, clock);
    }
}
