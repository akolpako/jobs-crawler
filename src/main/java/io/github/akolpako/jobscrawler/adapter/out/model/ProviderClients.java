package io.github.akolpako.jobscrawler.adapter.out.model;

import io.github.akolpako.jobscrawler.application.port.out.model.ModelCatalog;
import io.github.akolpako.jobscrawler.domain.model.OfferedModel;
import io.github.akolpako.jobscrawler.domain.model.ProviderAccess;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/** The client of each provider, picked by the provider of the AI settings. */
@Component
class ProviderClients implements ModelCatalog {

    private final Map<ProviderKind, ProviderClient> clients;

    ProviderClients(List<ProviderClient> clients) {
        this.clients =
                clients.stream().collect(Collectors.toUnmodifiableMap(ProviderClient::provider, Function.identity()));
    }

    @Override
    public List<OfferedModel> models(ProviderKind provider, ProviderAccess access) {
        return client(provider).models(access);
    }

    @Override
    public List<OfferedModel> modelsQuickly(ProviderKind provider, ProviderAccess access) {
        return client(provider).modelsQuickly(access);
    }

    ProviderClient client(ProviderKind provider) {
        ProviderClient client = clients.get(provider);
        if (client == null) {
            throw new IllegalStateException("No client of the provider " + provider.key());
        }
        return client;
    }
}
