package io.github.akolpako.jobscrawler.wiring;

import io.github.akolpako.jobscrawler.application.model.AgentCallService;
import io.github.akolpako.jobscrawler.application.model.ModelAccess;
import io.github.akolpako.jobscrawler.application.model.ModelChoicesService;
import io.github.akolpako.jobscrawler.application.model.ModelKeyService;
import io.github.akolpako.jobscrawler.application.model.ModelOptionsService;
import io.github.akolpako.jobscrawler.application.model.ModelPlanService;
import io.github.akolpako.jobscrawler.application.model.ModelSettingsService;
import io.github.akolpako.jobscrawler.application.model.ModelUsageService;
import io.github.akolpako.jobscrawler.application.model.ProviderService;
import io.github.akolpako.jobscrawler.application.model.UnknownModelsLine;
import io.github.akolpako.jobscrawler.application.port.in.model.ConfigureModelUseCase;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.EvaluationModel;
import io.github.akolpako.jobscrawler.application.port.out.model.AgentActivity;
import io.github.akolpako.jobscrawler.application.port.out.model.ModelCatalog;
import io.github.akolpako.jobscrawler.application.port.out.model.ModelSettingsRepository;
import io.github.akolpako.jobscrawler.application.port.out.model.ModelTables;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderAccessRepository;
import io.github.akolpako.jobscrawler.application.port.out.run.RunRepository;
import io.github.akolpako.jobscrawler.domain.model.PreferenceTables;
import java.time.Clock;
import java.util.stream.Collectors;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** The beans of the AI settings and the keys of the model providers. */
@Configuration(proxyBeanMethods = false)
class ModelUseCaseConfiguration {

    /** The providers whose table names preferred models for the tiers. */
    @Bean
    PreferenceTables preferenceTables(ModelTables tables) {
        return new PreferenceTables(tables.providers().stream()
                .filter(provider -> tables.table(provider)
                        .map(table -> !table.tiers().isEmpty())
                        .orElse(false))
                .collect(Collectors.toSet()));
    }

    @Bean
    ModelSettingsService modelSettingsService(
            ModelSettingsRepository settings, PreferenceTables tiers, ModelTables tables) {
        return new ModelSettingsService(settings, tiers, tables);
    }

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
    ModelKeyService modelKeyService(
            ProviderAccessRepository keys,
            ModelSettingsRepository settings,
            ModelCatalog catalog,
            ModelTables tables,
            Clock clock) {
        return new ModelKeyService(keys, settings, catalog, new UnknownModelsLine(tables), clock);
    }

    @Bean
    ProviderService providerService(
            ModelKeyService keyModels,
            ModelOptionsService options,
            ModelSettingsRepository settings,
            ProviderAccessRepository keys) {
        return new ProviderService(keyModels, options, settings, keys);
    }

    @Bean
    ModelChoicesService modelChoicesService(
            ConfigureModelUseCase settings, ProviderAccessRepository keys, ModelTables tables) {
        return new ModelChoicesService(settings, keys, tables);
    }

    @Bean
    ModelAccess modelAccess(
            ModelSettingsRepository settings,
            ProviderAccessRepository keys,
            ModelTables tables,
            ModelKeyService keyModels) {
        return new ModelAccess(settings, keys, tables, keyModels);
    }

    @Bean
    ModelUsageService modelUsageService(RunRepository runs, Clock clock) {
        return new ModelUsageService(runs, clock);
    }
}
