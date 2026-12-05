package io.github.akolpako.jobscrawler;

import io.github.akolpako.jobscrawler.application.model.ModelKeyService;
import io.github.akolpako.jobscrawler.application.model.ModelSettingsService;
import io.github.akolpako.jobscrawler.application.port.in.model.ConfigureModelUseCase;
import io.github.akolpako.jobscrawler.application.port.out.model.ModelKeyRepository;
import io.github.akolpako.jobscrawler.application.port.out.model.ModelSettingsRepository;
import io.github.akolpako.jobscrawler.domain.model.PreferenceTables;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import java.time.Clock;
import java.util.Set;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** The beans of the AI settings and the keys of the model providers. */
@Configuration(proxyBeanMethods = false)
class ModelUseCaseConfiguration {

    /** Every provider the server knows has a table of preferred models. */
    @Bean
    PreferenceTables preferenceTables() {
        return new PreferenceTables(Set.of(ProviderKind.values()));
    }

    @Bean
    ModelSettingsService modelSettingsService(ModelSettingsRepository settings, PreferenceTables tables) {
        return new ModelSettingsService(settings, tables);
    }

    @Bean
    ModelKeyService modelKeyService(ModelKeyRepository keys, ConfigureModelUseCase settings, Clock clock) {
        return new ModelKeyService(keys, settings, clock);
    }
}
