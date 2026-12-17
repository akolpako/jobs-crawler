package io.github.akolpako.jobscrawler.application.collect;

import io.github.akolpako.jobscrawler.application.port.out.evaluation.CriteriaRepository;
import io.github.akolpako.jobscrawler.application.port.out.run.RunRepository;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyRepository;

/** What a collection run reads and writes: the vacancies, its own record and the criteria the texts are ordered by. */
public record CollectStores(VacancyRepository vacancies, RunRepository runs, CriteriaRepository criteria) {}
