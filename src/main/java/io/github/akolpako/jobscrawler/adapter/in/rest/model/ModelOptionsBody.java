package io.github.akolpako.jobscrawler.adapter.in.rest.model;

import io.github.akolpako.jobscrawler.application.port.in.model.ModelOptions;
import java.time.LocalDate;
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
        EstimateBody estimate,
        LocalDate pricesAsOf,
        AgentBody agent) {

    static ModelOptionsBody from(ModelOptions options) {
        return new ModelOptionsBody(
                options.tasks().stream().map(TaskOptionBody::from).toList(),
                options.providers().stream().map(ProviderOptionBody::from).toList(),
                options.presets().stream().map(PresetOptionBody::from).toList(),
                new EstimateBody(options.typicalVacancies(), false),
                options.pricesAsOf(),
                new AgentBody(options.lastAgentCall()));
    }
}
