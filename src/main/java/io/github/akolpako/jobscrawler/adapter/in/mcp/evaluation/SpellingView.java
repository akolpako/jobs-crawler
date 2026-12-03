package io.github.akolpako.jobscrawler.adapter.in.mcp.evaluation;

import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpViews;
import io.github.akolpako.jobscrawler.application.port.in.place.SpellingTask;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import org.jspecify.annotations.Nullable;

/**
 * A spelling of a place for the filter agent to mark.
 *
 * @param key       what the answer names
 * @param raw       the spelling as the site first wrote it
 * @param vacancies how many vacancies have it
 * @param example   the latest of them
 */
record SpellingView(String key, String raw, long vacancies, Example example) {

    static SpellingView from(SpellingTask task) {
        Vacancy example = task.example();
        return new SpellingView(
                task.spelling().key(),
                task.spelling().raw(),
                task.vacancies(),
                new Example(
                        McpViews.idOf(example),
                        example.role(),
                        example.company(),
                        example.sources().getFirst().source(),
                        example.city()));
    }

    /**
     * @param company {@code null} when the posting hides the employer
     * @param source  the site that wrote the spelling
     * @param city    the spelling as this vacancy has it
     */
    record Example(
            String id,
            String role,
            @Nullable String company,
            String source,
            @Nullable String city) {}
}
