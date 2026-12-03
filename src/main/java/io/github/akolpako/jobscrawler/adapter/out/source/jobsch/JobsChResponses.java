package io.github.akolpako.jobscrawler.adapter.out.source.jobsch;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.OffsetDateTime;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** Fields of the jobs.ch API responses the adapter reads. Every field may be missing in a response. */
final class JobsChResponses {

    private JobsChResponses() {}

    /**
     * {@code GET /api/v1/public/search}.
     *
     * @param totalHits the size of the whole result, {@code 0} for a search that matches nothing; a search result
     *                  always has it
     */
    record SearchResponse(
            @JsonProperty("total_hits") @Nullable Integer totalHits,
            @JsonProperty("current_page") @Nullable Integer currentPage,
            @JsonProperty("num_pages") @Nullable Integer numPages,
            @Nullable List<Document> documents) {}

    /** One vacancy in the search results. An empty {@code companyName} means the employer is hidden. */
    record Document(
            @JsonProperty("job_id") @Nullable String jobId,
            @Nullable String title,
            @JsonProperty("company_name") @Nullable String companyName,
            @Nullable String place,
            @JsonProperty("publication_date") @Nullable OffsetDateTime publicationDate,

            @JsonProperty("initial_publication_date") @Nullable
            OffsetDateTime initialPublicationDate,

            @JsonProperty("language_skills") @Nullable List<LanguageSkill> languageSkills) {}

    /** @param level 1 Basic knowledge, 2 Intermediate, 3 Fluent, 4 Native language */
    record LanguageSkill(
            @Nullable String language, @Nullable Integer level) {}

    /**
     * {@code GET /api/v1/public/search/job/<job_id>}.
     *
     * @param template     the whole posting as an HTML page
     * @param templateText an HTML fragment, sometimes shorter than {@code template}
     * @param isActive     {@code false} once the posting is taken down; {@code null} when the response lacks it
     * @param externalUrl  the posting on the employer's site; empty when it has none
     */
    record JobDetail(
            @Nullable String template,
            @JsonProperty("template_text") @Nullable String templateText,
            @JsonProperty("is_active") @Nullable Boolean isActive,
            @JsonProperty("external_url") @Nullable String externalUrl) {}
}
