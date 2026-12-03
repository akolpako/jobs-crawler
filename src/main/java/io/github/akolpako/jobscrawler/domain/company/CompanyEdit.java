package io.github.akolpako.jobscrawler.domain.company;

import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * What the user sets in a company; the agent's findings are not part of it.
 *
 * @param blocked {@code null} unless the company is blocked
 * @param watched the company is on the watch list
 * @param target  {@code null} unless the company is on the user's list of targets
 */
public record CompanyEdit(
        String name,
        List<String> aliases,
        Company.@Nullable Block blocked,
        boolean watched,
        Company.@Nullable Target target) {

    public CompanyEdit {
        Objects.requireNonNull(name, "name");
        aliases = List.copyOf(aliases);
    }
}
