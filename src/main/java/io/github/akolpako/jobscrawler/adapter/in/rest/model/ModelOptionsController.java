package io.github.akolpako.jobscrawler.adapter.in.rest.model;

import io.github.akolpako.jobscrawler.application.port.in.model.ModelOptionsQuery;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** What the plan of the AI tasks can be made of. Answers without a call to a provider. */
@RestController
@RequestMapping("/api/model/options")
class ModelOptionsController {

    private final ModelOptionsQuery options;

    ModelOptionsController(ModelOptionsQuery options) {
        this.options = options;
    }

    @GetMapping
    ModelOptionsBody get() {
        return ModelOptionsBody.from(options.options());
    }
}
