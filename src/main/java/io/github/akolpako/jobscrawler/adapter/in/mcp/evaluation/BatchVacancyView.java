package io.github.akolpako.jobscrawler.adapter.in.mcp.evaluation;

import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpViews;
import io.github.akolpako.jobscrawler.adapter.in.mcp.vacancy.AttrsView;
import io.github.akolpako.jobscrawler.adapter.in.mcp.vacancy.DuplicateLinkView;
import io.github.akolpako.jobscrawler.adapter.in.mcp.vacancy.MarkView;
import io.github.akolpako.jobscrawler.application.port.in.company.ShownCompanies;
import io.github.akolpako.jobscrawler.domain.place.CityPlaces;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import java.time.LocalDate;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * @param places      the places its city was recognised as; {@code null} when it was not recognised as places
 * @param remote      {@code true} when its city means remote work; {@code null} otherwise
 * @param company     the name of its stored company; the one the site gave while it has none
 * @param marks       the marks of the filter stage, for the rating to see
 * @param duplicateOf the earlier vacancy it may repeat, for the rating's check of duplicates by meaning
 * @param translation the stored translation or same-language mark; {@code null} when the vacancy has none
 */
record BatchVacancyView(
        String id,
        @Nullable String company,
        @Nullable String companyId,
        String role,
        @Nullable String city,
        @Nullable List<BatchPlaceView> places,
        @Nullable Boolean remote,
        @Nullable LocalDate postedAt,
        AttrsView attrs,
        List<MarkView> marks,
        @Nullable String text,
        @Nullable DuplicateLinkView duplicateOf,
        @Nullable BatchTranslationView translation) {

    static BatchVacancyView from(Vacancy vacancy, ShownCompanies companies, CityPlaces cityPlaces) {
        return new BatchVacancyView(
                McpViews.idOf(vacancy),
                companies.nameOf(vacancy.companyId(), vacancy.company()),
                vacancy.companyId(),
                vacancy.role(),
                cityPlaces.judgedCity(vacancy.city()),
                cityPlaces instanceof CityPlaces.Located located
                        ? located.places().stream().map(BatchPlaceView::from).toList()
                        : null,
                cityPlaces instanceof CityPlaces.Remote ? true : null,
                vacancy.postedAt(),
                AttrsView.from(vacancy.attrs()),
                vacancy.evaluation().marks().stream().map(MarkView::from).toList(),
                vacancy.text(),
                DuplicateLinkView.from(vacancy.duplicateOf()),
                BatchTranslationView.from(vacancy.translation()));
    }
}
