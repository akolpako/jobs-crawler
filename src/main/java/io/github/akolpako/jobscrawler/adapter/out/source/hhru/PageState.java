package io.github.akolpako.jobscrawler.adapter.out.source.hhru;

import java.util.List;
import java.util.Locale;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jspecify.annotations.Nullable;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * A page of the site: the state it carries as JSON in a {@code template} element, from which everything is read, and
 * the page around it, looked at only for the signs of a check.
 *
 * @param state {@code null} when the page has no state or it is not a JSON object
 * @param rest  the page without its templates, the state among them
 */
record PageState(@Nullable JsonNode state, Document rest) {

    private static final JsonMapper JSON = JsonMapper.shared();
    private static final String STATE = "template#HH-Lux-InitialState";
    /** The state of an ordinary page has such words too, so only the page around it counts. */
    private static final List<String> CHECK_SIGNS = List.of("captcha", "ddos-guard", "ddosguard");

    static PageState of(String html) {
        Document page = Jsoup.parse(html);
        Element template = page.selectFirst(STATE);
        JsonNode state = template == null ? null : read(template.wholeText());
        page.select("template").remove();
        return new PageState(state, page);
    }

    /** The object at {@code path} of the state; {@code null} when there is none. */
    @Nullable
    JsonNode object(String... path) {
        JsonNode node = state;
        for (String field : path) {
            node = Fields.object(node, field);
        }
        return node;
    }

    /** The page is a captcha or a page of the site's protection against bots. */
    boolean isCheck() {
        String page = rest.outerHtml().toLowerCase(Locale.ROOT);
        return CHECK_SIGNS.stream().anyMatch(page::contains);
    }

    private static @Nullable JsonNode read(String json) {
        try {
            JsonNode node = JSON.readTree(json);
            return node.isObject() ? node : null;
        } catch (JacksonException e) {
            return null;
        }
    }
}
