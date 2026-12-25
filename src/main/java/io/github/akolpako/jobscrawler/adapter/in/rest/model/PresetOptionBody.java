package io.github.akolpako.jobscrawler.adapter.in.rest.model;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ApiKeys;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.application.port.in.model.PresetOption;
import io.github.akolpako.jobscrawler.domain.model.ModelTier;
import java.util.List;
import java.util.Map;

/**
 * What a preset gives now.
 *
 * @param tasks without the tasks it has no available model for
 */
record PresetOptionBody(@KeysOf(ModelTier.class) String tier, List<PresetModelBody> tasks) {

    static PresetOptionBody from(PresetOption option) {
        return new PresetOptionBody(
                ApiKeys.of(option.tier()),
                option.models().entrySet().stream()
                        .sorted(Map.Entry.comparingByKey())
                        .map(entry -> PresetModelBody.from(entry.getKey(), entry.getValue()))
                        .toList());
    }
}
