package io.github.akolpako.jobscrawler.adapter.out.source.linkedin;

import io.github.akolpako.jobscrawler.domain.vacancy.Attrs;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyCard;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Element;
import org.jspecify.annotations.Nullable;

/**
 * The cards of one page of the guest search, an HTML fragment of {@code <li>} elements. A card without a number or
 * a title is skipped and the others are kept: one broken card must not lose the page.
 *
 * @param items the {@code <li>} elements of the page, broken cards included; {@code 0} means no page follows
 * @param cards the cards that could be read, each number once
 */
record SearchCards(int items, List<VacancyCard> cards) {

    private static final Pattern URN = Pattern.compile("jobPosting:(\\d+)");
    private static final Pattern VIEW_LINK =
            Pattern.compile("^https://([a-z]{2,3}\\.|www\\.)?linkedin\\.com/jobs/view/" + "(?:[^/?#]*-)?(\\d{7,})/?$");

    SearchCards {
        cards = List.copyOf(cards);
    }

    static SearchCards parse(String html) {
        List<Element> items = Jsoup.parseBodyFragment(html).select("li");
        Set<String> ids = new HashSet<>();
        List<VacancyCard> cards = new ArrayList<>();
        for (Element item : items) {
            card(item).filter(card -> ids.add(card.externalId())).ifPresent(cards::add);
        }
        return new SearchCards(items.size(), cards);
    }

    private static Optional<VacancyCard> card(Element item) {
        String id = number(item);
        String title = text(item, ".base-search-card__title");
        if (id == null || title == null) {
            return Optional.empty();
        }
        try {
            return Optional.of(new VacancyCard(
                    LinkedInSource.ID,
                    id,
                    url(item, id),
                    title,
                    text(item, ".base-search-card__subtitle"),
                    text(item, ".job-search-card__location"),
                    postedAt(item),
                    Attrs.NONE,
                    CompanyLogo.in(item)));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    private static @Nullable String number(Element item) {
        for (Element element : item.select("[data-entity-urn]")) {
            Matcher urn = URN.matcher(element.attr("data-entity-urn"));
            if (urn.find()) {
                return urn.group(1);
            }
        }
        return null;
    }

    /** The card's own link without its query, which only tracks the click; the canonical address without one. */
    private static String url(Element item, String id) {
        Element link = item.selectFirst("a.base-card__full-link[href], a.base-card[href]");
        if (link != null) {
            String href = link.attr("href");
            int query = href.indexOf('?');
            String bare = query < 0 ? href : href.substring(0, query);
            Matcher view = VIEW_LINK.matcher(bare);
            if (view.matches() && view.group(2).equals(id)) {
                return bare;
            }
        }
        return LinkedInSource.viewUrl(id);
    }

    private static @Nullable LocalDate postedAt(Element item) {
        Element time = item.selectFirst("time[datetime]");
        if (time == null) {
            return null;
        }
        try {
            return LocalDate.parse(time.attr("datetime"));
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    private static @Nullable String text(Element item, String selector) {
        Element element = item.selectFirst(selector);
        if (element == null) {
            return null;
        }
        String text = element.text().strip();
        return text.isEmpty() ? null : text;
    }
}
