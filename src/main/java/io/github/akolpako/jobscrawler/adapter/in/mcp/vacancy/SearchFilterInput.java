package io.github.akolpako.jobscrawler.adapter.in.mcp.vacancy;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * Which vacancies {@code vacancies_search} lists; every field may be left out.
 *
 * @param status         {@code null} for every status
 * @param source         {@code null} for every source
 * @param q              {@code null} for any role and company
 * @param evaluatedSince {@code null} for any evaluation time
 * @param untranslated   {@code null} counts as {@code false}
 * @param group          {@code null} for any vacancy, rated or not
 */
record SearchFilterInput(
        @JsonPropertyDescription("Any of these statuses; omit for every status") @Nullable
        List<String> status,

        @JsonPropertyDescription("Source id, for example jobsch") @Nullable
        String source,

        @JsonPropertyDescription(
                "Part of the role or the company, a name or an alias of the stored company included, case ignored")
        @Nullable
        String q,

        @JsonPropertyDescription(
                "ISO instant, for example 2026-11-15T08:00:00Z: only vacancies the agent evaluated " + "at or after it")
        @Nullable
        String evaluatedSince,

        @JsonPropertyDescription("true for only the vacancies without a translation saved with "
                + "vacancy_save_translation, an English one included; default false")
        @Nullable
        Boolean untranslated,

        @JsonPropertyDescription("Only rated vacancies: green, yellow or red for one band, without the watch list; "
                + "watch for those on the watch list; rated for all of them; omit for any vacancy")
        @Nullable
        String group) {}
