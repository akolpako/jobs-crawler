package io.github.akolpako.jobscrawler.adapter.in.mcp.duplicate;

import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpKeys;
import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.ToolResults;
import io.github.akolpako.jobscrawler.application.port.in.duplicate.DuplicatePair;
import io.github.akolpako.jobscrawler.application.port.in.duplicate.MergeDuplicatesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.duplicate.QueryDuplicatesUseCase;
import io.github.akolpako.jobscrawler.application.port.out.shared.Paging;
import io.github.akolpako.jobscrawler.application.port.out.shared.ResultPage;
import io.github.akolpako.jobscrawler.domain.duplicate.JournalVerdict;
import io.github.akolpako.jobscrawler.domain.shared.Actor;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpTool.McpAnnotations;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.stereotype.Component;

/** The journal of duplicates, and merging two vacancies the user calls one and splitting a merged one off. */
@Component
public class DuplicateTools {

    static final int PAGE_SIZE = 50;

    private final MergeDuplicatesUseCase duplicates;
    private final QueryDuplicatesUseCase query;
    private final ToolResults results;

    DuplicateTools(MergeDuplicatesUseCase duplicates, QueryDuplicatesUseCase query, ToolResults results) {
        this.duplicates = duplicates;
        this.query = query;
        this.results = results;
    }

    @McpTool(
            name = "duplicates_list",
            description = "Lists the pairs of vacancies the journal of duplicates holds, "
                    + "each by its latest decision, newest first, " + PAGE_SIZE
                    + " per page: who decided (system, user, "
                    + "agent), the verdict and the rule, the signals the server read (containment of the texts, length "
                    + "ratio, words, title, place, reference number, same site, listed, status of the other vacancy), and "
                    + "both vacancies in short. Verdicts: merged, merged_hidden, parallel, reposted, doubtful, none (no "
                    + "duplicate, the closest candidate), not_duplicate, split. checked is the latest decision of the server "
                    + "when the user decided last. Read only: merging and splitting are the user's call. Links made before "
                    + "the journal have no entries; vacancy_get shows them in group.",
            annotations =
                    @McpAnnotations(
                            readOnlyHint = true,
                            destructiveHint = false,
                            idempotentHint = true,
                            openWorldHint = false))
    CallToolResult list(
            @McpToolParam(description = "The verdicts of the latest decisions to list; omit for all", required = false)
                    @Nullable
                    List<String> verdicts,
            @McpToolParam(description = "Zero-based page; default 0", required = false) @Nullable Integer page) {
        return results.call("duplicates_list", () -> {
            Set<JournalVerdict> wanted = verdicts == null
                    ? Set.of()
                    : verdicts.stream()
                            .map(key -> McpKeys.parse(JournalVerdict.class, key.strip(), "verdict"))
                            .collect(Collectors.toSet());
            ResultPage<DuplicatePair> found = query.pairs(wanted, new Paging(page == null ? 0 : page, PAGE_SIZE));
            return new DuplicatePageView(
                    found.items().stream().map(DuplicatePairView::from).toList(),
                    found.paging().page(),
                    found.paging().size(),
                    found.total());
        });
    }

    @McpTool(
            name = "vacancy_merge",
            description = """
            Merges two vacancies the user said are one: the vacancy stays with its postings and notes, status merged, \
            part of the vacancy it is merged into (into a merged vacancy means into its primary), and leaves the \
            review and the evaluation; vacancy_split takes it back. Call it only on the user's word, never on your \
            own judgement: a pair you think is one vacancy (an agency without the client's name, a doubtful pair of \
            review_get) is shown to the user first. Without into, merges into the vacancy of its duplicateOf. \
            Refused for a vacancy the user works on (shortlisted, preparing, prepared, applied). Returns the \
            primary.""",
            annotations =
                    @McpAnnotations(
                            readOnlyHint = false,
                            destructiveHint = false,
                            idempotentHint = true,
                            openWorldHint = false))
    CallToolResult merge(
            @McpToolParam(description = "The vacancy to merge") String id,
            @McpToolParam(
                            description = "The vacancy to merge it into; omit for the one in duplicateOf",
                            required = false)
                    @Nullable
                    String into) {
        return results.call(
                "vacancy_merge", () -> PostingView.from(duplicates.merge(id, blankToNull(into), Actor.AGENT)));
    }

    @McpTool(
            name = "vacancy_split",
            description = """
            Splits a merged vacancy off the vacancy it is merged into, when the user said it is a vacancy of its \
            own: no link stays, and it goes back to the evaluation (status fetched, or discovered without a text). \
            Call it only on the user's word. Refused for a vacancy that is not merged. Returns the vacancy.""",
            annotations =
                    @McpAnnotations(
                            readOnlyHint = false,
                            destructiveHint = false,
                            idempotentHint = false,
                            openWorldHint = false))
    CallToolResult split(@McpToolParam(description = "The merged vacancy") String id) {
        return results.call("vacancy_split", () -> PostingView.from(duplicates.split(id, Actor.AGENT)));
    }

    private static @Nullable String blankToNull(@Nullable String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
