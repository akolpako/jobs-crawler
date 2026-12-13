package io.github.akolpako.jobscrawler.application.vacancy;

import io.github.akolpako.jobscrawler.application.port.in.vacancy.EvaluationWords;
import io.github.akolpako.jobscrawler.application.port.in.vacancy.QueryVacanciesUseCase;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CriteriaRepository;
import io.github.akolpako.jobscrawler.application.port.out.shared.Paging;
import io.github.akolpako.jobscrawler.application.port.out.shared.ResultPage;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyFinder;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyRepository;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancySearch;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancySummary;
import io.github.akolpako.jobscrawler.application.shared.PipelineClock;
import io.github.akolpako.jobscrawler.domain.evaluation.Breakdown;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria;
import io.github.akolpako.jobscrawler.domain.evaluation.CriteriaVersion;
import io.github.akolpako.jobscrawler.domain.evaluation.Rating;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

public class VacancyQueryService implements QueryVacanciesUseCase {

    private final VacancyFinder finder;
    private final VacancyRepository vacancies;
    private final CriteriaRepository criteria;
    private final PipelineClock clock;

    public VacancyQueryService(
            VacancyFinder finder, VacancyRepository vacancies, CriteriaRepository criteria, PipelineClock clock) {
        this.finder = finder;
        this.vacancies = vacancies;
        this.criteria = criteria;
        this.clock = clock;
    }

    @Override
    public ResultPage<VacancySummary> search(VacancySearch search, Paging paging) {
        return finder.search(search, paging);
    }

    @Override
    public ResultPage<VacancySummary> closedInPreparation(Paging paging) {
        return finder.closedInPreparationSince(clock.now().minus(Duration.ofDays(CLOSED_FOR_DAYS)), paging);
    }

    @Override
    public Map<String, EvaluationWords> wordsOf(List<VacancySummary> listed) {
        Map<Integer, Optional<Criteria>> versions = new HashMap<>();
        return listed.stream()
                .collect(Collectors.toUnmodifiableMap(
                        VacancySummary::id, vacancy -> words(vacancy, ratedBy(vacancy.criteriaVersion(), versions))));
    }

    private static EvaluationWords words(VacancySummary vacancy, @Nullable Criteria ratedBy) {
        List<String> marks =
                vacancy.marks().stream().map(mark -> mark.label(ratedBy)).toList();
        Rating rating = vacancy.rating();
        if (rating == null) {
            return new EvaluationWords(List.of(), List.of(), marks, null);
        }
        return new EvaluationWords(
                Breakdown.plus(rating, ratedBy),
                Breakdown.minus(rating, ratedBy),
                marks,
                Breakdown.ofFound(rating, ratedBy).orElse(null));
    }

    @Override
    public Optional<Vacancy> find(String id) {
        return vacancies.findById(id);
    }

    /** The criteria of a version, read once per call. */
    private @Nullable Criteria ratedBy(@Nullable Integer version, Map<Integer, Optional<Criteria>> versions) {
        if (version == null) {
            return null;
        }
        return versions.computeIfAbsent(version, v -> criteria.findByVersion(v).map(CriteriaVersion::criteria))
                .orElse(null);
    }
}
