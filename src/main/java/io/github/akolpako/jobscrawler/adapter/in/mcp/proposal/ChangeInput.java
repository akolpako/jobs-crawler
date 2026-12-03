package io.github.akolpako.jobscrawler.adapter.in.mcp.proposal;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpKeys;
import io.github.akolpako.jobscrawler.domain.proposal.ChangeOp;
import io.github.akolpako.jobscrawler.domain.proposal.RuleChange;
import io.github.akolpako.jobscrawler.domain.proposal.RuleTarget;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

record ChangeInput(
        @JsonPropertyDescription("hard_rule, plus, minus, title_pass, title_fail or title_override")
        String target,

        @JsonPropertyDescription("add, remove or update") String op,

        @JsonPropertyDescription("The rule changed: a hard rule's key, the number of a plus or minus, the title "
                + "word; leave out for an add")
        @Nullable
        String key,

        @JsonPropertyDescription(
                "The rule as it is now, copied from criteria_get or the title rules; leave out for " + "an add")
        @Nullable
        RuleInput before,

        @JsonPropertyDescription("The rule as it becomes; leave out for a remove") @Nullable
        RuleInput after) {

    RuleChange toDomain() {
        RuleTarget parsedTarget = McpKeys.parse(RuleTarget.class, Objects.requireNonNull(target, "target"), "target");
        ChangeOp parsedOp = McpKeys.parse(ChangeOp.class, Objects.requireNonNull(op, "op"), "op");
        RuleInput was = before;
        RuleInput becomes = after;
        return RuleChange.of(
                parsedTarget,
                parsedOp,
                key,
                was == null ? null : was.toDomain(parsedTarget),
                becomes == null ? null : becomes.toDomain(parsedTarget));
    }
}
