package io.github.akolpako.jobscrawler.adapter.out.source.hhru;

import io.github.akolpako.jobscrawler.application.port.out.collect.SearchPage;
import io.github.akolpako.jobscrawler.domain.shared.InvisibleChars;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyCard;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.JsonNode;

/** The cards in the state of a search page. Only the fields named here are read; the rest is never looked at. */
final class SearchResults {

    private static final Logger log = LoggerFactory.getLogger(SearchResults.class);

    /** How many cards the site puts on a page. */
    private static final int PAGE_SIZE = 50;

    private SearchResults() {}

    /**
     * The cards of the page and whether it is the last one.
     *
     * @return empty when the page is not a page of results: its list or total is missing, the two contradict each
     *     other, or not one card can be read
     */
    static Optional<SearchPage> parse(PageState state, String source, int page) {
        JsonNode result = state.object("vacancySearchResult");
        JsonNode vacancies = Fields.array(result, "vacancies");
        Long total = Fields.whole(result, "totalResults");
        if (vacancies == null || total == null) {
            return Optional.empty();
        }
        boolean cardsExpected = total > (long) page * PAGE_SIZE;
        if (vacancies.isEmpty()) {
            return cardsExpected ? Optional.empty() : Optional.of(new SearchPage(List.of(), true));
        }
        Map<String, VacancyCard> cards = new LinkedHashMap<>();
        for (JsonNode vacancy : vacancies) {
            card(vacancy, source).ifPresent(card -> cards.putIfAbsent(card.externalId(), card));
        }
        if (total == 0 || cards.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(new SearchPage(List.copyOf(cards.values()), (page + 1L) * PAGE_SIZE >= total));
    }

    private static Optional<VacancyCard> card(JsonNode vacancy, String source) {
        Long number = Fields.whole(vacancy, "vacancyId");
        String name = Fields.string(vacancy, "name");
        String title = name == null ? "" : InvisibleChars.remove(name).strip();
        if (number == null || number <= 0 || title.isEmpty()) {
            log.warn("hh.ru card skipped, {}", title.isEmpty() ? "no title" : "no number");
            return Optional.empty();
        }
        return Optional.of(new VacancyCard(
                source,
                number.toString(),
                HhRuSource.BASE_URL + "/vacancy/" + number,
                title,
                company(vacancy),
                Fields.string(Fields.object(vacancy, "area"), "name"),
                published(vacancy),
                Compensation.attrs(vacancy),
                null));
    }

    private static @Nullable String company(JsonNode vacancy) {
        JsonNode company = Fields.object(vacancy, "company");
        String shown = Fields.string(company, "visibleName");
        return shown == null ? Fields.string(company, "name") : shown;
    }

    /** The day in the time zone the site gives with it. */
    private static @Nullable LocalDate published(JsonNode vacancy) {
        String time = Fields.string(Fields.object(vacancy, "publicationTime"), "$");
        if (time == null) {
            return null;
        }
        try {
            return OffsetDateTime.parse(time).toLocalDate();
        } catch (DateTimeException e) {
            return null;
        }
    }
}
