package io.github.akolpako.jobscrawler.adapter.in.rest.evaluation;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.NotFoundException;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.RestRefusal;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.CriteriaSaved;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.ManageCriteriaUseCase;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * The criteria and their versions. Saving makes a new version; with reevaluation, the evaluated
 * vacancies of an older version that are recent enough go back to the hard filters. A save that changes only weights
 * sends nothing back: the evaluated vacancies move over to the new version and get a new score.
 */
@RestController
@RequestMapping("/api/criteria")
class CriteriaController {

    private final ManageCriteriaUseCase criteria;

    CriteriaController(ManageCriteriaUseCase criteria) {
        this.criteria = criteria;
    }

    /** The active version; 404 until criteria are saved. */
    @GetMapping
    CriteriaResponse active() {
        return criteria.active()
                .map(CriteriaResponse::from)
                .orElseThrow(() -> new NotFoundException(RestRefusal.NO_CRITERIA.with()));
    }

    /** Newest first. */
    @GetMapping("/versions")
    List<CriteriaResponse> versions() {
        return criteria.versions().stream().map(CriteriaResponse::from).toList();
    }

    /** How many vacancies a save would send back to evaluation, for the user to decide before saving. */
    @GetMapping("/reevaluation")
    ReevaluationResponse reevaluation() {
        return new ReevaluationResponse(criteria.reevaluationCount());
    }

    /**
     * Saves the criteria as a new version, while the version they were made from is still the active one; 409
     * otherwise.
     *
     * @param reevaluate {@code false} to keep the evaluated vacancies as they are, for a change of wording; ignored
     *                   when only the weights changed
     */
    @PutMapping
    CriteriaSavedResponse save(
            @RequestBody CriteriaRequest request, @RequestParam(defaultValue = "true") boolean reevaluate) {
        CriteriaSaved saved = criteria.saveOver(request.over(), request.toDomain(), reevaluate);
        return new CriteriaSavedResponse(CriteriaResponse.from(saved.version()), saved.reevaluated(), saved.rescored());
    }
}
