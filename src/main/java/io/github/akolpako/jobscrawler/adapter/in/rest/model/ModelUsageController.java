package io.github.akolpako.jobscrawler.adapter.in.rest.model;

import io.github.akolpako.jobscrawler.application.port.in.model.ModelUsageQuery;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** What the built-in evaluation spent, for the AI settings. */
@RestController
class ModelUsageController {

    private final ModelUsageQuery usage;

    ModelUsageController(ModelUsageQuery usage) {
        this.usage = usage;
    }

    /** The runs of the built-in evaluation of the last {@code days} days (1 to 366) and their cost. */
    @GetMapping("/api/model/usage")
    ModelUsageBody usage(@RequestParam(defaultValue = "30") int days) {
        return ModelUsageBody.from(usage.usage(days));
    }
}
