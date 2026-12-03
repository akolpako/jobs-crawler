package io.github.akolpako.jobscrawler.application.port.in.evaluation;

import io.github.akolpako.jobscrawler.domain.evaluation.CriteriaVersion;
import java.util.Objects;

/**
 * @param version     the new active version
 * @param reevaluated vacancies sent back to the hard filters
 * @param rescored    vacancies moved over to the new version without a new evaluation, because only the weights
 *                    changed; the rated ones among them got a new score
 */
public record CriteriaSaved(CriteriaVersion version, int reevaluated, int rescored) {

    public CriteriaSaved {
        Objects.requireNonNull(version, "version");
    }
}
