package io.github.akolpako.jobscrawler.application.evaluation;

import io.github.akolpako.jobscrawler.application.port.out.evaluation.CriteriaRepository;
import io.github.akolpako.jobscrawler.application.port.out.run.RunRepository;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyRepository;

/** Where the evaluation reads and writes: the vacancies it hands out, the criteria it judges by, its runs. */
public record EvaluationStores(VacancyRepository vacancies, CriteriaRepository criteria, RunRepository runs) {}
