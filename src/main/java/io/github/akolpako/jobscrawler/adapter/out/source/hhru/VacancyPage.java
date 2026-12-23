package io.github.akolpako.jobscrawler.adapter.out.source.hhru;

import io.github.akolpako.jobscrawler.adapter.out.source.HtmlText;
import io.github.akolpako.jobscrawler.domain.vacancy.Attrs;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.JsonNode;

/**
 * One vacancy in the state of its page. The state carries the employer's manager and contacts too: they are never
 * read.
 */
record VacancyPage(JsonNode vacancy) {

    /** Empty when the page is not a page of a vacancy. */
    static Optional<VacancyPage> of(PageState state) {
        JsonNode vacancy = state.object("vacancyView", "vacancyFull", "vacancy");
        return vacancy == null ? Optional.empty() : Optional.of(new VacancyPage(vacancy));
    }

    boolean isOf(String number) {
        Long id = Fields.whole(vacancy, "vacancyId");
        return id != null && number.equals(id.toString());
    }

    /** Whether the vacancy is in the archive; {@code null} when the page does not say. */
    @Nullable
    Boolean archived() {
        return Fields.flag(Fields.object(vacancy, "status"), "archived");
    }

    /**
     * The description, then a line with the key skills and one with the pay, when given.
     *
     * @return empty when the page has no description
     */
    String text() {
        String html = Fields.string(vacancy, "description");
        String description = html == null ? "" : HtmlText.toPlainText(html);
        if (description.isEmpty()) {
            return "";
        }
        List<String> parts = new ArrayList<>(List.of(description));
        List<String> skills = skills();
        if (!skills.isEmpty()) {
            parts.add("Ключевые навыки: " + String.join(", ", skills));
        }
        Compensation.of(vacancy).flatMap(Compensation::line).ifPresent(parts::add);
        return String.join("\n\n", parts);
    }

    /**
     * What the key skills are when they are not a list of words, the only shape known; empty when they are or when
     * there are none.
     */
    Optional<String> unknownSkills() {
        JsonNode skills = vacancy.get("keySkills");
        if (skills == null || skills.isNull()) {
            return Optional.empty();
        }
        if (!skills.isArray()) {
            return Optional.of(skills.getNodeType().toString());
        }
        return skills.valueStream()
                .filter(skill -> !skill.isString())
                .map(skill -> "a list with " + skill.getNodeType())
                .findFirst();
    }

    Attrs attrs() {
        return Compensation.attrs(vacancy);
    }

    private List<String> skills() {
        JsonNode skills = Fields.array(vacancy, "keySkills");
        return skills == null
                ? List.of()
                : skills.valueStream()
                        .map(JsonNode::stringValue)
                        .map(String::strip)
                        .filter(skill -> !skill.isEmpty())
                        .toList();
    }
}
