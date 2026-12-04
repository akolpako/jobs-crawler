package io.github.akolpako.jobscrawler.adapter.in.mcp.proposal;

import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpKeys;
import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpRefusal;
import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.ToolResults;
import io.github.akolpako.jobscrawler.application.port.in.proposal.ManageRuleProposalsUseCase;
import io.github.akolpako.jobscrawler.application.port.in.proposal.ProposalAnswer;
import io.github.akolpako.jobscrawler.application.port.in.proposal.ProposalDraft;
import io.github.akolpako.jobscrawler.domain.proposal.DecisionChannel;
import io.github.akolpako.jobscrawler.domain.proposal.ProposalSource;
import io.github.akolpako.jobscrawler.domain.proposal.ProposalStatus;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpTool.McpAnnotations;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.stereotype.Component;

/**
 * The agent's proposals to change the rules from the statistics, and the user's answers said in the chat. The agent
 * proposes; only the user's explicit yes accepts.
 */
@Component
public class RuleProposalTools {

    private static final int DEFAULT_LIMIT = 50;
    private static final int MAX_LIMIT = 200;
    private static final String ACCEPTED = "accepted";
    private static final String REJECTED = "rejected";

    private final ManageRuleProposalsUseCase proposals;
    private final ToolResults results;

    RuleProposalTools(ManageRuleProposalsUseCase proposals, ToolResults results) {
        this.proposals = proposals;
        this.results = results;
    }

    @McpTool(
            name = "rule_proposals_list",
            description = """
            The proposals to change the criteria and the title rules, newest first, with the user's answers: \
            status pending, accepted (appliedTo: the version of the criteria or settings it went into; \
            alreadyInPlace true when the rules held the change already and nothing was written), rejected \
            (reason: the user's words) or outdated (accepted after the rule had changed otherwise; nothing \
            applied). Read \
            them before proposing: what waits or was rejected is not proposed again.""",
            annotations =
                    @McpAnnotations(
                            readOnlyHint = true,
                            destructiveHint = false,
                            idempotentHint = true,
                            openWorldHint = false))
    CallToolResult list(
            @McpToolParam(description = "pending, accepted, rejected, outdated; leave out for all", required = false)
                    @Nullable
                    List<String> statuses,
            @McpToolParam(description = "At most this many, 50 when left out, up to 200", required = false) @Nullable
                    Integer limit) {
        return results.call("rule_proposals_list", () -> {
            List<ProposalStatus> parsed = statuses == null
                    ? List.of()
                    : statuses.stream()
                            .map(status -> McpKeys.parse(ProposalStatus.class, status, "status"))
                            .toList();
            int size = limit == null ? DEFAULT_LIMIT : Math.min(limit, MAX_LIMIT);
            return proposals.list(parsed, size).stream()
                    .map(RuleProposalView::from)
                    .toList();
        });
    }

    @McpTool(
            name = "rule_proposal_create",
            description = """
            Proposes one change of a rule for the user to answer, built on the statistics: a frequent reject \
            reason or other mark (review_get, source reject_reasons or other_marks), or the audit of the title \
            rules (title_rules_audit, source title_audit). The change is structured so that an accepted one is \
            applied as it is: before is the rule exactly as it is now (criteria_get, title_rules_audit), after the \
            rule as it becomes, in the format of its list. An add has no key: a new hard rule gets its key from \
            its label, a new plus or minus the next number. Refused when the change does not fit the rules as they \
            are now, when a proposal of the same change waits for the user, or when the user rejected it and the \
            evidence has not doubled since. Never decides: an unattended run only proposes.""",
            annotations =
                    @McpAnnotations(
                            readOnlyHint = false,
                            destructiveHint = false,
                            idempotentHint = false,
                            openWorldHint = false))
    CallToolResult create(
            @McpToolParam(description = "reject_reasons, other_marks or title_audit") String source,
            @McpToolParam(description = "The grounds for the user, with the figures, in one or two sentences")
                    String evidence,
            @McpToolParam(description = "The figure the grounds rest on: rejections, marks or titles")
                    int evidenceCount,
            @McpToolParam(description = "The change") ChangeInput change) {
        return results.call(
                "rule_proposal_create",
                () -> RuleProposalView.from(proposals.create(new ProposalDraft(
                        McpKeys.parse(ProposalSource.class, source, "source"),
                        evidence,
                        evidenceCount,
                        Objects.requireNonNull(change, "change").toDomain()))));
    }

    @McpTool(
            name = "rule_proposal_decide",
            description = """
            Records the user's answer to a proposal, said in the chat. Only on the user's explicit answer to this \
            very proposal: accepted only after the user's yes to it, never on your own. accepted applies the \
            change: the criteria get a new version and send evaluated vacancies back to evaluation, as a save in \
            the UI does; the title rules are saved in the settings. When the rules hold the change already, it is \
            accepted with alreadyInPlace and nothing is written; when the rule changed otherwise since the \
            proposal, nothing is applied and the proposal becomes outdated. rejected needs the user's reason.""",
            annotations =
                    @McpAnnotations(
                            readOnlyHint = false,
                            destructiveHint = true,
                            idempotentHint = false,
                            openWorldHint = false))
    CallToolResult decide(
            @McpToolParam(description = "The proposal id") String id,
            @McpToolParam(description = "accepted or rejected") String decision,
            @McpToolParam(description = "The user's words, copied as said; required for rejected", required = false)
                    @Nullable
                    String reason) {
        return results.call(
                "rule_proposal_decide",
                () -> RuleProposalView.from(
                        proposals.decide(id, new ProposalAnswer(accepted(decision), DecisionChannel.CHAT, reason))));
    }

    private static boolean accepted(String decision) {
        return switch (decision) {
            case ACCEPTED -> true;
            case REJECTED -> false;
            default -> throw new InvalidValueException(McpRefusal.UNKNOWN_DECISION.with(decision, ACCEPTED, REJECTED));
        };
    }
}
