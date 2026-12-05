package io.github.akolpako.jobscrawler.application.port.out.model;

import io.github.akolpako.jobscrawler.domain.model.ModelTable;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import java.util.Optional;
import java.util.Set;

/** The tables of prices and preferred models the server ships with. */
public interface ModelTables {

    /** Empty for a provider the server has no table of: it can neither price its models nor choose them. */
    Optional<ModelTable> table(ProviderKind provider);

    Set<ProviderKind> providers();
}
