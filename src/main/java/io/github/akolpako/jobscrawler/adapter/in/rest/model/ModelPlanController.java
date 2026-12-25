package io.github.akolpako.jobscrawler.adapter.in.rest.model;

import io.github.akolpako.jobscrawler.application.port.in.model.ConfigurePlanUseCase;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Which model does each AI task, and who works on the vacancies. */
@RestController
@RequestMapping("/api/model/plan")
class ModelPlanController {

    private final ConfigurePlanUseCase configure;

    ModelPlanController(ConfigurePlanUseCase configure) {
        this.configure = configure;
    }

    /** With nothing saved yet the {@code version} is null; the plan is Balanced with a key, without one no task has a model. */
    @GetMapping
    ModelPlanBody get() {
        return ModelPlanBody.from(configure.plan());
    }

    /** Replaces the plan stored with the {@code version} of the body; 409 when someone saved in between. */
    @PutMapping
    ModelPlanBody put(@RequestBody ModelPlanRequest body) {
        return ModelPlanBody.from(configure.savePlan(body.toDomain()));
    }
}
