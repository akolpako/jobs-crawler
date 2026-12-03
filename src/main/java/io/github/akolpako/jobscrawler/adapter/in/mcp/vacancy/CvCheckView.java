package io.github.akolpako.jobscrawler.adapter.in.mcp.vacancy;

import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpKeys;
import io.github.akolpako.jobscrawler.domain.vacancy.CvCheck;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * The check of a CV file, flat; no score.
 *
 * @param extractability {@code null} with {@code keywords}
 * @param parseIssues    empty with {@code keywords}
 */
record CvCheckView(
        String method,
        String file,
        Instant checkedAt,
        @Nullable String extractability,
        List<String> parseIssues,
        List<String> gaps) {

    static CvCheckView from(CvCheck check) {
        return switch (check.result()) {
            case CvCheck.Parsed parsed ->
                new CvCheckView(
                        "resume_matcher",
                        parsed.file(),
                        check.checkedAt(),
                        McpKeys.of(parsed.extractability()),
                        parsed.parseIssues(),
                        parsed.gaps());
            case CvCheck.WordsOnly words ->
                new CvCheckView("keywords", words.file(), check.checkedAt(), null, List.of(), words.gaps());
        };
    }
}
