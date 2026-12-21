package io.github.akolpako.jobscrawler.adapter.out.source.tecnoempleo;

import io.github.akolpako.jobscrawler.application.port.out.collect.SearchPage;
import io.github.akolpako.jobscrawler.domain.shared.InvisibleChars;
import io.github.akolpako.jobscrawler.domain.shared.Texts;
import io.github.akolpako.jobscrawler.domain.vacancy.Attrs;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyCard;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.nodes.Node;
import org.jsoup.nodes.TextNode;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * A page of the site's search. Each card follows its anchor {@code a[name=rf-…]}; the right column of the card holds
 * the date, the place in {@code <b>} with the form of work after it, the function and, on some, a yearly salary.
 */
final class SearchResults {

    private static final Logger log = LoggerFactory.getLogger(SearchResults.class);

    /** The search form, on a page with results and on one without alike. */
    private static final String RESULT_PAGE = "form#pre select#pr";

    private static final String SPAIN = "España";
    private static final String REMOTE = "100% remoto";
    private static final String EURO = "EUR";
    private static final Pattern DATE = Pattern.compile("\\b(\\d{2})/(\\d{2})/(\\d{4})\\b");
    private static final Pattern WORKPLACE = Pattern.compile("\\(([^)]+)\\)");
    /** Yearly gross, {@code b/a}: a range or one amount, thousands after a dot. */
    private static final Pattern SALARY =
            Pattern.compile("(\\d{1,3}(?:\\.\\d{3})*)\\s*€(?:\\s*-\\s*(\\d{1,3}(?:\\.\\d{3})*)\\s*€)?\\s*b/a");

    private SearchResults() {}

    /**
     * The cards of the page and whether it is the last one.
     *
     * @return empty when the page is not a page of the site's search
     */
    static Optional<SearchPage> parse(Document page, String source) {
        if (page.selectFirst(RESULT_PAGE) == null) {
            return Optional.empty();
        }
        Map<String, VacancyCard> cards = new LinkedHashMap<>();
        for (Element anchor : page.select("a[name^=rf-]")) {
            card(anchor.nextElementSibling(), source).ifPresent(card -> cards.putIfAbsent(card.externalId(), card));
        }
        List<VacancyCard> found = new ArrayList<>(cards.values());
        boolean last = found.isEmpty() || page.selectFirst("link[rel=next]") == null;
        return Optional.of(new SearchPage(found, last));
    }

    private static Optional<VacancyCard> card(@Nullable Element block, String source) {
        Element link = block == null ? null : block.selectFirst("h3 a[href]");
        if (block == null || link == null) {
            log.warn("Tecnoempleo card without a posting link skipped");
            return Optional.empty();
        }
        String href = link.attr("href");
        Optional<String> path = PostingPath.ofLink(href);
        String title = InvisibleChars.remove(link.text()).strip();
        if (path.isEmpty() || title.isEmpty()) {
            log.warn("Tecnoempleo card skipped, {}: {}", path.isEmpty() ? "not a posting path" : "no title", href);
            return Optional.empty();
        }
        Element company = block.selectFirst("h3 + a");
        Element column = block.selectFirst("div.col-lg-3");
        return Optional.of(new VacancyCard(
                source,
                path.get(),
                "https://" + PostingPath.HOST + "/" + path.get(),
                title,
                company == null
                        ? null
                        : InvisibleChars.removeToNull(company.text().strip()),
                column == null ? null : place(column),
                column == null ? null : date(column.text()),
                column == null ? Attrs.NONE : attrs(column),
                null));
    }

    /** The place with the country at the end, so the place is known to be in Spain; Spain alone when remote. */
    private static @Nullable String place(Element column) {
        Element place = column.selectFirst("b");
        String name = place == null ? "" : InvisibleChars.remove(place.text()).strip();
        if (Texts.factOrNull(name) == null) {
            return null;
        }
        return REMOTE.equalsIgnoreCase(name) ? SPAIN : name + ", " + SPAIN;
    }

    private static Attrs attrs(Element column) {
        Salary salary = salary(column.text());
        return new Attrs(
                salary == null ? null : salary.from(),
                salary == null ? null : salary.to(),
                salary == null ? null : EURO,
                null,
                workplace(column),
                null);
    }

    /** As the site writes it: the form in brackets after the place, or remote instead of a place. */
    private static @Nullable String workplace(Element column) {
        Element place = column.selectFirst("b");
        if (place == null) {
            return null;
        }
        if (REMOTE.equalsIgnoreCase(place.text().strip())) {
            return REMOTE;
        }
        Node after = place.nextSibling();
        if (!(after instanceof TextNode text)) {
            return null;
        }
        Matcher form = WORKPLACE.matcher(text.text());
        return form.find() ? InvisibleChars.removeToNull(form.group(1).strip()) : null;
    }

    /** The day of the card, the day the posting was last updated. */
    private static @Nullable LocalDate date(String text) {
        Matcher date = DATE.matcher(text);
        if (!date.find()) {
            return null;
        }
        try {
            return LocalDate.of(
                    Integer.parseInt(date.group(3)), Integer.parseInt(date.group(2)), Integer.parseInt(date.group(1)));
        } catch (DateTimeException e) {
            return null;
        }
    }

    private static @Nullable Salary salary(String text) {
        Matcher salary = SALARY.matcher(text.toLowerCase(Locale.ROOT));
        if (!salary.find()) {
            return null;
        }
        Integer from = amount(salary.group(1));
        String upper = salary.group(2);
        Integer to = upper == null ? null : amount(upper);
        return from == null || (upper != null && to == null) ? null : new Salary(from, to);
    }

    private static @Nullable Integer amount(String digits) {
        try {
            return Integer.valueOf(digits.replace(".", ""));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** @param to {@code null} when the card gives one amount */
    private record Salary(int from, @Nullable Integer to) {}
}
