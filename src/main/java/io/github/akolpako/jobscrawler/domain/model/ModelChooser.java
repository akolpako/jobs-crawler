package io.github.akolpako.jobscrawler.domain.model;

import java.util.List;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * Picks the models of a tier: for each role the first id of the tier's list that the key may use and the table
 * prices. A model the table does not know is never picked, however new: without a price it could not count against
 * the limit by money.
 */
public final class ModelChooser {

    private ModelChooser() {}

    /** @param available the ids the provider gives the key */
    public static TierChoice choose(ModelTier tier, ModelTable table, Set<String> available) {
        TierModels models = table.tier(tier);
        return new TierChoice(tier, first(models.small(), table, available), first(models.large(), table, available));
    }

    private static @Nullable RoleChoice first(List<String> preferred, ModelTable table, Set<String> available) {
        for (int index = 0; index < preferred.size(); index++) {
            String id = preferred.get(index);
            if (available.contains(id) && table.find(id).isPresent()) {
                return new RoleChoice(id, index > 0);
            }
        }
        return null;
    }
}
