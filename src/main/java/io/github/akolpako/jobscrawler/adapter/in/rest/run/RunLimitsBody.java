package io.github.akolpako.jobscrawler.adapter.in.rest.run;

import java.math.BigDecimal;

/**
 * The limits a run of the built-in evaluation started with.
 *
 * @param vacanciesPerStage how many vacancies the run takes for the filter and for the rating each
 * @param costUsd           how many dollars the run may spend; 0 means no limit by money
 */
record RunLimitsBody(int vacanciesPerStage, BigDecimal costUsd) {}
