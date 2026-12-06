package io.github.akolpako.jobscrawler.adapter.in.rest.cv;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.NotFoundException;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.RestRefusal;
import io.github.akolpako.jobscrawler.application.port.in.cv.CheckCvUseCase;
import io.github.akolpako.jobscrawler.application.port.in.vacancy.UnknownVacancyException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/** The CV against one vacancy. */
@RestController
class CvFitController {

    private final CheckCvUseCase checks;

    CvFitController(CheckCvUseCase checks) {
        this.checks = checks;
    }

    @GetMapping("/api/vacancies/{id}/cv-fit")
    CvFitBody fit(@PathVariable String id) {
        try {
            return CvFitBody.from(checks.fit(id));
        } catch (UnknownVacancyException e) {
            throw new NotFoundException(RestRefusal.NO_VACANCY.with(e.id()));
        }
    }
}
