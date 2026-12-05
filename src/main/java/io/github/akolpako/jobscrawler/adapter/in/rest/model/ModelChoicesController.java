package io.github.akolpako.jobscrawler.adapter.in.rest.model;

import io.github.akolpako.jobscrawler.application.port.in.model.ModelChoicesQuery;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** What each tier and each model gives now; read only, it never calls the provider. */
@RestController
@RequestMapping("/api/model/choices")
class ModelChoicesController {

    private final ModelChoicesQuery choices;

    ModelChoicesController(ModelChoicesQuery choices) {
        this.choices = choices;
    }

    @GetMapping
    ModelChoicesBody get() {
        return ModelChoicesBody.from(choices.choices());
    }
}
