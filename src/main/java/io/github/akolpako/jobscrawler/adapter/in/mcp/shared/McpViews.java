package io.github.akolpako.jobscrawler.adapter.in.mcp.shared;

import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import java.util.Objects;

/** What the views of the tools share: the id of a stored vacancy. */
public final class McpViews {

    private McpViews() {}

    public static String idOf(Vacancy vacancy) {
        return Objects.requireNonNull(vacancy.id(), "stored vacancy has no id");
    }
}
