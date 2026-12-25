package io.github.akolpako.jobscrawler.adapter.in.rest.model;

import io.github.akolpako.jobscrawler.application.port.in.model.ModelOptions;
import io.github.akolpako.jobscrawler.domain.model.AiTask;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;

/**
 * What the form of the plan needs.
 *
 * @param pricesAsOf the oldest of the dates the prices were looked up
 */
record ModelOptionsBody(
        List<TaskOptionBody> tasks,
        List<ProviderOptionBody> providers,
        List<PresetOptionBody> presets,
        LocalDate pricesAsOf,
        AgentBody agent) {

    static ModelOptionsBody from(ModelOptions options) {
        return new ModelOptionsBody(
                Arrays.stream(AiTask.values()).map(TaskOptionBody::from).toList(),
                options.providers().stream().map(ProviderOptionBody::from).toList(),
                options.presets().stream().map(PresetOptionBody::from).toList(),
                options.pricesAsOf(),
                new AgentBody(options.lastAgentCall()));
    }
}
