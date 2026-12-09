package io.github.akolpako.jobscrawler.adapter.out.source.tecnoempleo;

import io.github.akolpako.jobscrawler.adapter.out.source.HtmlText;
import io.github.akolpako.jobscrawler.domain.vacancy.Attrs;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jspecify.annotations.Nullable;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * The page of one posting: its canonical address, the JSON-LD {@code JobPosting} that marks it as a posting page, the
 * description with its lines and the side list of facts. JSON-LD is read strictly by type: a field of another type
 * counts as missing.
 *
 * @param canonical the address in {@code link[rel=canonical]}; empty when the page has none
 * @param posting   the top-level {@code JobPosting} object; {@code null} when the page has none
 */
record PostingPage(String canonical, @Nullable JsonNode posting, Document page) {

    private static final JsonMapper JSON = JsonMapper.shared();
    private static final String REMOTE = "100% remoto";
    private static final String LOGO_STORE = "https://www.tecnoempleo.com/logotipos/";

    static PostingPage of(Document page) {
        Element canonical = page.selectFirst("link[rel=canonical]");
        return new PostingPage(canonical == null ? "" : canonical.attr("href").strip(), posting(page), page);
    }

    /** The page is a posting and its canonical address ends with {@code number}. */
    boolean isPostingOf(String number) {
        return posting != null && canonical.endsWith("/" + number);
    }

    boolean isPosting() {
        return posting != null;
    }

    /**
     * The description with its lines, then a line {@code <label>: <value>} for each row of the side list that has
     * both; the description of the JSON-LD, one line, when the markup has none.
     *
     * @return empty when the page has no description
     */
    String text() {
        Element description = page.selectFirst("[itemprop=description]");
        String text = description == null ? "" : HtmlText.toPlainText(description.html());
        if (text.isEmpty()) {
            String fallback = string(posting, "description");
            text = fallback == null ? "" : HtmlText.toPlainText(fallback);
        }
        if (text.isEmpty()) {
            return "";
        }
        List<String> facts = page.select("li.list-item").stream()
                .map(PostingPage::fact)
                .flatMap(Optional::stream)
                .toList();
        return facts.isEmpty() ? text : text + "\n\n" + facts.stream().collect(Collectors.joining("\n"));
    }

    /** The salary per year and the remote form of work of the JSON-LD, with the employment type. */
    Attrs attrs() {
        JsonNode salary = object(posting, "baseSalary");
        JsonNode value = object(salary, "value");
        Integer from = whole(value, "minValue");
        Integer to = whole(value, "maxValue");
        String currency = string(salary, "currency");
        boolean yearly = "YEAR".equals(string(value, "unitText"));
        boolean paid = yearly && currency != null && (from != null || to != null);
        return new Attrs(
                paid ? from : null,
                paid ? to : null,
                paid ? currency : null,
                null,
                "TELECOMMUTE".equals(string(posting, "jobLocationType")) ? REMOTE : null,
                string(posting, "employmentType"));
    }

    /** The employer's logo when it lies in the site's logo store; an address elsewhere is not taken. */
    @Nullable
    String logoUrl() {
        String logo = string(object(posting, "hiringOrganization"), "logo");
        return logo != null && logo.startsWith(LOGO_STORE) ? logo : null;
    }

    private static Optional<String> fact(Element row) {
        Element value = row.selectFirst("> span.float-end");
        Element label = row.selectFirst("> span.d-inline-block");
        if (value == null || label == null) {
            return Optional.empty();
        }
        String labelText = HtmlText.toPlainText(label.html()).strip();
        String valueText = HtmlText.toPlainText(value.html()).strip();
        return labelText.isEmpty() || valueText.isEmpty()
                ? Optional.empty()
                : Optional.of(labelText + ": " + valueText);
    }

    private static @Nullable JsonNode posting(Document page) {
        for (Element script : page.select("script[type=application/ld+json]")) {
            JsonNode node = read(script.data());
            if (node != null && node.isObject() && "JobPosting".equals(string(node, "@type"))) {
                return node;
            }
        }
        return null;
    }

    private static @Nullable JsonNode read(String json) {
        try {
            return JSON.readTree(json);
        } catch (JacksonException e) {
            return null;
        }
    }

    private static @Nullable JsonNode object(@Nullable JsonNode node, String field) {
        JsonNode child = node == null ? null : node.get(field);
        return child != null && child.isObject() ? child : null;
    }

    private static @Nullable String string(@Nullable JsonNode node, String field) {
        JsonNode child = node == null ? null : node.get(field);
        if (child == null || !child.isString()) {
            return null;
        }
        String text = child.stringValue().strip();
        return text.isEmpty() ? null : text;
    }

    private static @Nullable Integer whole(@Nullable JsonNode node, String field) {
        JsonNode child = node == null ? null : node.get(field);
        return child != null && child.isIntegralNumber() && child.canConvertToInt() ? child.intValue() : null;
    }
}
