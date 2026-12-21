package io.github.akolpako.jobscrawler.adapter.in.rest.run;

import java.math.BigDecimal;

/**
 * The limits a run of the built-in evaluation started with.
 *
 * @param vacanciesPerStage how many vacancies the run takes for the filter and for the rating each
 * @param costUsd           in dollars: the run takes no batch, brief or translation whose estimated price would take
 *                          it past this, a batch shrinking to what is left; only a correction of a batch already
 *                          started may take it over; 0 means no limit by money, the default
 */
record RunLimitsBody(int vacanciesPerStage, BigDecimal costUsd) {}
