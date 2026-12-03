package io.github.akolpako.jobscrawler.adapter.in.mcp.company;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * What a brief found about a company besides its text; a field left out keeps what is stored.
 *
 * @param redFlags       {@code null} keeps the stored red flags; an empty list clears them
 * @param rating         {@code null} keeps the stored rating
 * @param interviewStyle {@code null} keeps the stored style
 */
record BriefFindingsInput(
        @JsonPropertyDescription("Layoffs, losses or restructuring found") @Nullable
        List<RedFlagInput> redFlags,

        @JsonPropertyDescription("The employer rating a web search showed") @Nullable
        EmployerRatingInput rating,

        @JsonPropertyDescription("unknown, practical (tasks, design, experience) or leetcode (algorithm rounds)")
        @Nullable
        String interviewStyle) {}
