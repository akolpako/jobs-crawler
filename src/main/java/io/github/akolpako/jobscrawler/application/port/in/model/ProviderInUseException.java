package io.github.akolpako.jobscrawler.application.port.in.model;

import io.github.akolpako.jobscrawler.domain.model.AiTask;
import io.github.akolpako.jobscrawler.domain.model.ModelRefusal;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.shared.LocalizedException;
import java.util.List;

/** The access to a provider is not deleted while saved choices use it. */
public class ProviderInUseException extends LocalizedException {

    private final List<AiTask> tasks;

    public ProviderInUseException(ProviderKind provider, List<AiTask> tasks) {
        super(ModelRefusal.PROVIDER_IN_USE.with(provider.display(), tasks.size()), null);
        this.tasks = List.copyOf(tasks);
    }

    /** The tasks that would be left without a model. */
    public List<AiTask> tasks() {
        return tasks;
    }
}
