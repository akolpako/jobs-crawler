package io.github.akolpako.jobscrawler.application.fake;

import io.github.akolpako.jobscrawler.application.port.out.model.ModelTables;
import io.github.akolpako.jobscrawler.domain.model.ModelTable;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import java.util.Arrays;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/** The tables it is built with, and none for any other provider. */
public final class FakeModelTables implements ModelTables {

    private final Map<ProviderKind, ModelTable> tables;

    public FakeModelTables(ModelTable... tables) {
        this.tables = Arrays.stream(tables).collect(Collectors.toMap(ModelTable::provider, Function.identity()));
    }

    @Override
    public Optional<ModelTable> table(ProviderKind provider) {
        return Optional.ofNullable(tables.get(provider));
    }

    @Override
    public Set<ProviderKind> providers() {
        return tables.keySet();
    }
}
