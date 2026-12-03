package io.github.akolpako.jobscrawler.adapter.in.rest.evaluation;

/**
 * @param version     the new active version
 * @param reevaluated vacancies sent back to the hard filters
 * @param rescored    vacancies moved over to the new version with a new score, because only the weights changed
 */
record CriteriaSavedResponse(CriteriaResponse version, int reevaluated, int rescored) {}
