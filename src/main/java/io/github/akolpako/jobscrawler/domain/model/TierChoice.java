package io.github.akolpako.jobscrawler.domain.model;

import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * The models a tier gives now.
 *
 * @param small {@code null} when no model of the tier's list is available
 * @param large {@code null} when no model of the tier's list is available
 */
public record TierChoice(
        ModelTier tier,
        @Nullable RoleChoice small,
        @Nullable RoleChoice large) {

    public TierChoice {
        Objects.requireNonNull(tier, "tier");
    }

    /** Whether both roles have a model, so that a run can start. */
    public boolean complete() {
        return small != null && large != null;
    }
}
