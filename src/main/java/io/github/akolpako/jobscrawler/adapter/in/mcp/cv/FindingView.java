package io.github.akolpako.jobscrawler.adapter.in.mcp.cv;

import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpKeys;
import io.github.akolpako.jobscrawler.domain.cv.CvFinding;
import io.github.akolpako.jobscrawler.domain.cv.CvKeyword;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * What one check without a model found: its key, its severity and its values, enums as lower-case keys. The values
 * of a key are those of the REST API; a value the check could not tell is left out.
 */
record FindingView(String key, String severity, Map<String, Object> values) {

    static FindingView from(CvFinding finding) {
        Values values = new Values();
        switch (finding) {
            case CvFinding.Extraction extraction ->
                values.put("level", McpKeys.of(extraction.level()))
                        .put("chars", extraction.chars())
                        .put("pagesWithoutText", extraction.pagesWithoutText())
                        .put("unmapped", extraction.unmapped());
            case CvFinding.CopyProtection protection -> values.put("forbidden", protection.forbidden());
            case CvFinding.Contacts contacts ->
                values.put("email", McpKeys.of(contacts.email()))
                        .put("phone", McpKeys.of(contacts.phone()))
                        .put("linkedin", McpKeys.of(contacts.linkedin()));
            case CvFinding.Sections sections ->
                values.put("found", keys(sections.found())).put("missing", keys(sections.missing()));
            case CvFinding.Dates dates ->
                values.put("formats", keys(dates.formats()))
                        .put("ranges", dates.ranges())
                        .put("descending", dates.descending());
            case CvFinding.Length length -> values.put("pages", length.pages()).put("words", length.words());
            case CvFinding.Fonts fonts -> values.put("notEmbedded", fonts.notEmbedded());
            case CvFinding.Pictures pictures -> values.put("count", pictures.count());
            case CvFinding.Layout layout ->
                values.put("columns", layout.columns())
                        .put("tables", layout.tables())
                        .put("textBoxes", layout.textBoxes());
            case CvFinding.Characters characters -> values.put("examples", characters.examples());
            case CvFinding.FileSize size -> values.put("size", size.bytes());
            case CvFinding.Language language -> values.put("language", language.language());
            case CvFinding.Keywords keywords ->
                values.put("source", McpKeys.of(keywords.source()))
                        .put(
                                "keywords",
                                keywords.keywords().stream()
                                        .map(FindingView::keyword)
                                        .toList());
            case CvFinding.LanguageMatch match ->
                values.put("vacancyLanguage", match.vacancyLanguage()).put("language", match.cvLanguage());
            case CvFinding.Headline headline ->
                values.put("named", headline.named()).put("role", headline.role());
        }
        return new FindingView(McpKeys.of(finding.key()), McpKeys.of(finding.severity()), values.map);
    }

    private static List<String> keys(List<? extends Enum<?>> constants) {
        return constants.stream().map(McpKeys::of).toList();
    }

    private static Map<String, Object> keyword(CvKeyword keyword) {
        return new Values()
                .put("term", keyword.term())
                .put("importance", McpKeys.ofNullable(keyword.importance()))
                .put("found", keyword.found())
                .map;
    }

    /** The values of one finding in their order, without those it does not know. */
    private static final class Values {

        private final Map<String, Object> map = new LinkedHashMap<>();

        private Values put(String name, @Nullable Object value) {
            if (value != null) {
                map.put(name, value);
            }
            return this;
        }
    }
}
