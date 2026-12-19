package io.github.akolpako.jobscrawler.adapter.in.rest.run;

import java.math.BigDecimal;

/**
 * The limits a run of the built-in evaluation started with.
 *
 * @param vacanciesPerStage how many vacancies the run takes for the filter and for the rating each
 * @param costUsd           in dollars: once the run has spent this much it calls the model no more, so its last call
 *                          may take it over; 0 means no limit by money
 */
record RunLimitsBody(int vacanciesPerStage, BigDecimal costUsd) {}
