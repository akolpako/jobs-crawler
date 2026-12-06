package io.github.akolpako.jobscrawler.adapter.in.rest.cv;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.NotFoundException;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.RestRefusal;
import io.github.akolpako.jobscrawler.application.port.in.cv.AdviseCvUseCase;
import io.github.akolpako.jobscrawler.application.port.in.cv.CheckCvUseCase;
import io.github.akolpako.jobscrawler.application.port.in.cv.ManageCvUseCase;
import io.github.akolpako.jobscrawler.application.port.in.vacancy.UnknownVacancyException;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** The CV against one vacancy: the checks without a model and the recommendations of a model. */
@RestController
class CvFitController {

    private final CheckCvUseCase checks;
    private final AdviseCvUseCase advice;
    private final ManageCvUseCase cvs;

    CvFitController(CheckCvUseCase checks, AdviseCvUseCase advice, ManageCvUseCase cvs) {
        this.checks = checks;
        this.advice = advice;
        this.cvs = cvs;
    }

    @GetMapping("/api/vacancies/{id}/cv-fit")
    CvFitBody fit(@PathVariable String id) {
        try {
            return CvFitBody.from(
                    checks.fit(id), advice.fit(id), advice.availability(cvs.cv().orElse(null)));
        } catch (UnknownVacancyException e) {
            throw new NotFoundException(RestRefusal.NO_VACANCY.with(e.id()));
        }
    }

    /** Starts the recommendations for the vacancy in the background; 409 while a call for it goes. */
    @PostMapping("/api/vacancies/{id}/cv-fit")
    @ResponseStatus(HttpStatus.ACCEPTED)
    CvAdviceStartedBody start(@PathVariable String id) {
        try {
            return new CvAdviceStartedBody(advice.startFit(id));
        } catch (UnknownVacancyException e) {
            throw new NotFoundException(RestRefusal.NO_VACANCY.with(e.id()));
        }
    }
}
