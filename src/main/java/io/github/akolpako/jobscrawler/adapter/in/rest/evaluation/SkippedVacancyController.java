package io.github.akolpako.jobscrawler.adapter.in.rest.evaluation;

import io.github.akolpako.jobscrawler.application.port.in.evaluation.RunBuiltInEvaluationUseCase;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** The vacancies the built-in evaluation passes over after one of its runs gave up on them, and their reset. */
@RestController
@RequestMapping("/api/evaluation/skipped")
class SkippedVacancyController {

    private final RunBuiltInEvaluationUseCase builtIn;

    SkippedVacancyController(RunBuiltInEvaluationUseCase builtIn) {
        this.builtIn = builtIn;
    }

    /** Latest refusal first; the same vacancies {@code builtIn.skipped} of the pipeline counts. */
    @GetMapping
    List<SkippedVacancyResponse> list() {
        return builtIn.skippedVacancies().stream()
                .map(SkippedVacancyResponse::from)
                .toList();
    }

    /** Lets the next run take them all again. 409 while a run goes. */
    @PostMapping("/reset")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void reset() {
        builtIn.resetSkipped();
    }
}
