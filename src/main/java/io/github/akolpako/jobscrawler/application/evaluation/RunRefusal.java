package io.github.akolpako.jobscrawler.application.evaluation;

import io.github.akolpako.jobscrawler.domain.run.RefusedVacancy;
import java.time.Instant;

/** A vacancy a run of the built-in evaluation gave up on, with that run. */
record RunRefusal(RefusedVacancy refused, String runId, Instant at) {}
