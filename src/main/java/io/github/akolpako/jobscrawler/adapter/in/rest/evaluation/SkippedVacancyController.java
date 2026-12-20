package io.github.akolpako.jobscrawler.adapter.in.rest.evaluation;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.NotFoundException;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.RestRefusal;
import io.github.akolpako.jobscrawler.application.port.in.company.QueryCompaniesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.company.ShownCompanies;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.RunBuiltInEvaluationUseCase;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.SkippedVacancy;
import io.github.akolpako.jobscrawler.application.port.in.vacancy.UnknownVacancyException;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** The vacancies the built-in evaluation passes over after one of its runs gave up on them, and their reset. */
@RestController
@RequestMapping("/api/evaluation/skipped")
class SkippedVacancyController {

    private final RunBuiltInEvaluationUseCase builtIn;
    private final QueryCompaniesUseCase companies;

    SkippedVacancyController(RunBuiltInEvaluationUseCase builtIn, QueryCompaniesUseCase companies) {
        this.builtIn = builtIn;
        this.companies = companies;
    }

    /** Latest refusal first; the same vacancies {@code builtIn.skipped} of the pipeline counts. */
    @GetMapping
    List<SkippedVacancyResponse> list() {
        List<SkippedVacancy> skipped = builtIn.skippedVacancies();
        ShownCompanies shown = ShownCompanies.of(companies, skipped.stream().map(SkippedVacancy::companyId));
        return skipped.stream()
                .map(vacancy -> SkippedVacancyResponse.from(vacancy, shown))
                .toList();
    }

    /** Lets the next run take them all again. 409 while a run goes. */
    @PostMapping("/reset")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void reset() {
        builtIn.resetSkipped();
    }

    /** Lets the next run take this one again. 404 for an unknown vacancy; 409 while a run goes or when not skipped. */
    @PostMapping("/{vacancyId}/reset")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void resetOne(@PathVariable String vacancyId) {
        try {
            builtIn.resetSkipped(vacancyId);
        } catch (UnknownVacancyException e) {
            throw new NotFoundException(RestRefusal.NO_VACANCY.with(e.id()));
        }
    }
}
