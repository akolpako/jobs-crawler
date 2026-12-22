package io.github.akolpako.jobscrawler.adapter.in.mcp.evaluation;

import io.github.akolpako.jobscrawler.adapter.in.mcp.company.CompanyView;
import io.github.akolpako.jobscrawler.adapter.in.mcp.place.PlaceView;
import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpKeys;
import io.github.akolpako.jobscrawler.application.port.in.company.ShownCompanies;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.Batch;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria;
import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * A leased batch.
 *
 * @param criteria  the parts of the criteria the stage needs
 * @param companies   the stored companies of a rating batch; empty for the filter stage
 * @param places      spellings of places a filter batch marks besides its vacancies
 * @param knownPlaces the stored regions and cities to look among before making a new one; empty without places
 * @param language    the user's main language the agent writes its own texts in
 */
record BatchView(
        String batchId,
        String stage,
        Instant leasedUntil,
        Object criteria,
        List<BatchVacancyView> vacancies,
        List<CompanyView> companies,
        List<SpellingView> places,
        List<PlaceView> knownPlaces,
        String language) {

    static BatchView from(Batch batch, ShownCompanies companies, LocalDate today, MainLanguage language) {
        Criteria criteria = batch.criteria().criteria();
        int version = batch.criteria().version();
        Object stageCriteria = switch (batch.stage()) {
            case FILTER -> FilterCriteriaView.from(version, criteria);
            case RATING -> RatingCriteriaView.from(version, criteria);
        };
        return new BatchView(
                batch.id(),
                McpKeys.of(batch.stage()),
                batch.leasedUntil(),
                stageCriteria,
                batch.vacancies().stream()
                        .map(vacancy -> BatchVacancyView.from(vacancy, companies, batch.placesOf(vacancy)))
                        .toList(),
                batch.companies().stream()
                        .map(company -> CompanyView.from(company, today))
                        .toList(),
                batch.places().spellings().stream().map(SpellingView::from).toList(),
                batch.places().known().stream().map(PlaceView::from).toList(),
                language.key());
    }
}
