package io.github.akolpako.jobscrawler.adapter.in.rest.model;

/**
 * What the costs are counted on.
 *
 * @param vacancies     new vacancies of a typical run
 * @param followsEffort whether a cost depends on the effort of the task; false while no usage per effort is known
 */
record EstimateBody(int vacancies, boolean followsEffort) {}
