package io.github.akolpako.jobscrawler.adapter.in.mcp.review;

import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.ToolResults;
import io.github.akolpako.jobscrawler.application.port.in.config.MainLanguageQuery;
import io.github.akolpako.jobscrawler.application.port.in.review.ReviewUseCase;
import io.github.akolpako.jobscrawler.application.port.in.vacancy.DecideUseCase;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpTool.McpAnnotations;
import org.springframework.stereotype.Component;

/** The review the user decides on, with the reasons and the texts of marks worth a change of the criteria. */
@Component
public class ReviewTools {

    private final ReviewUseCase review;
    private final DecideUseCase decide;
    private final ToolResults results;
    private final MainLanguageQuery language;

    ReviewTools(ReviewUseCase review, DecideUseCase decide, ToolResults results, MainLanguageQuery language) {
        this.review = review;
        this.decide = decide;
        this.results = results;
        this.language = language;
    }

    @McpTool(
            name = "review_get",
            description = """
            The review the user decides on, as in the UI: the evaluated vacancies waiting for a decision, by band \
            of the score (green, yellow, red; the highest score first inside a band), then the watch list: the rated \
            vacancies on the watch list (watched: rated first while their company was watched, or put there by \
            the user; companyWatched says whether the company is watched now), with their scores, in none of the \
            bands. Each row \
            has its score from 0 to 100 with the weights that make it up, the plus and minus texts, marks and flags \
            with labels (an other mark is labelled with the agent's words), the summary and the company's recent red flags. Also the last collect \
            run per source, how many applications were sent this month and in total, and the reasons the user may \
            reject a vacancy for (keys for vacancy_set_status), the most used first, each with the rejections of \
            the last 30 days, and the texts of the other marks of the last 30 days, the most frequent first: a \
            reason or a text with recent 3 or more is worth a change of the criteria to suggest. language: the user's main language, ISO 639-1; write your own texts in it, quotes stay in the language of the text.""",
            annotations =
                    @McpAnnotations(
                            readOnlyHint = true,
                            destructiveHint = false,
                            idempotentHint = true,
                            openWorldHint = false))
    CallToolResult reviewGet() {
        return results.call(
                "review_get",
                () -> ReviewView.from(
                        review.review(), decide.rejectReasons(), decide.otherMarks(), language.mainLanguage()));
    }
}
