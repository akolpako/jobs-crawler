package io.github.akolpako.jobscrawler.application.model;

import io.github.akolpako.jobscrawler.application.port.out.model.ModelTables;
import io.github.akolpako.jobscrawler.domain.model.ModelTable;
import io.github.akolpako.jobscrawler.domain.model.OfferedModel;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Tells the maintainer in the log which offered models the table lacks: automatic choice takes a model only once
 * the table prices it. Models the table leaves out on purpose are not named.
 */
public class UnknownModelsLine {

    private static final Logger log = LoggerFactory.getLogger(UnknownModelsLine.class);

    private final ModelTables tables;

    public UnknownModelsLine(ModelTables tables) {
        this.tables = tables;
    }

    public void log(ProviderKind provider, List<OfferedModel> offered) {
        Optional<ModelTable> table = tables.table(provider);
        if (table.isEmpty()) {
            return;
        }
        String unknown = offered.stream()
                .map(OfferedModel::id)
                .filter(id ->
                        table.get().find(id).isEmpty() && !table.get().ignored().containsKey(id))
                .collect(Collectors.joining(", "));
        if (!unknown.isEmpty()) {
            log.info("{} offers models the server does not know: {}", provider.display(), unknown);
        }
    }
}
