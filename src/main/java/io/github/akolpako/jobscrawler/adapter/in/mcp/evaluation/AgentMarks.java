package io.github.akolpako.jobscrawler.adapter.in.mcp.evaluation;

import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpRefusal;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

final class AgentMarks {

    private AgentMarks() {}

    /** The agent's marks as given: keys of hard rules, then the {@code other} text when there is one. */
    static List<Criteria.Mark> of(@Nullable List<String> keys, @Nullable String other) {
        List<Criteria.Mark> marks = new ArrayList<>();
        if (keys != null) {
            for (String key : keys) {
                if (Criteria.OTHER.equals(key)) {
                    if (other == null || other.isBlank()) {
                        throw new InvalidValueException(
                                McpRefusal.OTHER_MARK.with(Criteria.OTHER, Criteria.OTHER_MAX_LENGTH));
                    }
                    continue;
                }
                marks.add(Criteria.Mark.of(key));
            }
        }
        if (other != null && !other.isBlank()) {
            marks.add(Criteria.Mark.other(other));
        }
        return marks;
    }
}
