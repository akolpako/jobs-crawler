package io.github.akolpako.jobscrawler.adapter.in.mcp.proposal;

import static org.mockito.BDDMockito.given;

import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpCalls;
import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpSliceTest;
import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.ToolCallAssert;
import io.github.akolpako.jobscrawler.application.port.in.proposal.ManageRuleProposalsUseCase;
import io.github.akolpako.jobscrawler.application.port.in.proposal.ProposalAnswer;
import io.github.akolpako.jobscrawler.application.port.in.proposal.ProposalDraft;
import io.github.akolpako.jobscrawler.application.port.in.proposal.UnknownProposalException;
import io.github.akolpako.jobscrawler.domain.fixture.RuleProposalFixture;
import io.github.akolpako.jobscrawler.domain.proposal.DecisionChannel;
import io.github.akolpako.jobscrawler.domain.proposal.ProposalSource;
import io.github.akolpako.jobscrawler.domain.proposal.ProposalStatus;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

@McpSliceTest
class RuleProposalToolsTest {

    private static final Instant DECIDED_AT = Instant.parse("2026-11-21T08:00:00Z");
    private static final String EVIDENCE = "3 of 5 rejections in 30 days were for a required security clearance";

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private ManageRuleProposalsUseCase proposals;

    private McpCalls mcp;

    @BeforeEach
    void setUp() {
        mcp = new McpCalls(mvc);
    }

    @Test
    void list_statuses_givesProposalsWithAnswers() {
        given(proposals.list(List.of(ProposalStatus.ACCEPTED), 50))
                .willReturn(List.of(RuleProposalFixture.create()
                        .withId("p1")
                        .withChange(RuleProposalFixture.DROP_ENTWICKLER)
                        .accepted(DECIDED_AT, 4)
                        .build()));

        ToolCallAssert.assertThat(mcp.call("rule_proposals_list", Map.of("statuses", List.of("accepted"))))
                .isJson("""
                        [{"id": "p1", "createdAt": "2026-11-20T08:00:00Z", "source": "reject_reasons",
                          "evidence": "%s", "evidenceCount": 3,
                          "change": {"target": "title_pass", "op": "remove", "key": "entwickler",
                                     "before": "entwickler"},
                          "status": "accepted", "decidedAt": "2026-11-21T08:00:00Z", "decidedVia": "chat",
                          "reason": "yes", "appliedTo": 4}]""".formatted(EVIDENCE));
    }

    @Test
    void create_hardRuleToAdd_givesItToTheUseCase() {
        given(proposals.create(new ProposalDraft(
                        ProposalSource.REJECT_REASONS, EVIDENCE, 3, RuleProposalFixture.ADD_CLEARANCE)))
                .willReturn(RuleProposalFixture.create().withId("p1").build());

        ToolCallAssert.assertThat(mcp.call(
                        "rule_proposal_create",
                        Map.of(
                                "source",
                                "reject_reasons",
                                "evidence",
                                EVIDENCE,
                                "evidenceCount",
                                3,
                                "change",
                                Map.of(
                                        "target",
                                        "hard_rule",
                                        "op",
                                        "add",
                                        "after",
                                        Map.of(
                                                "label",
                                                "Security clearance",
                                                "fail",
                                                "Swiss security clearance required")))))
                .containsJson("""
                        {"id": "p1", "status": "pending",
                         "change": {"target": "hard_rule", "op": "add",
                                    "after": {"label": "Security clearance",
                                              "fail": "Swiss security clearance required"}}}""");
    }

    @Test
    void create_updateOfMinus_parsesTheRules() {
        given(proposals.create(new ProposalDraft(
                        ProposalSource.OTHER_MARKS, EVIDENCE, 4, RuleProposalFixture.HEAVIER_CONSULTING)))
                .willReturn(RuleProposalFixture.create()
                        .withId("p2")
                        .withChange(RuleProposalFixture.HEAVIER_CONSULTING)
                        .build());

        ToolCallAssert.assertThat(mcp.call(
                        "rule_proposal_create",
                        Map.of(
                                "source",
                                "other_marks",
                                "evidence",
                                EVIDENCE,
                                "evidenceCount",
                                4,
                                "change",
                                Map.of(
                                        "target",
                                        "minus",
                                        "op",
                                        "update",
                                        "key",
                                        "2",
                                        "before",
                                        Map.of("n", 2, "text", "Consulting or body leasing", "weight", -3),
                                        "after",
                                        Map.of("text", "Consulting or body leasing", "weight", -5)))))
                .containsJson("""
                        {"id": "p2", "change": {"key": "2",
                         "after": {"n": 2, "text": "Consulting or body leasing", "weight": -5}}}""");
    }

    @Test
    void create_unknownTarget_isError() {
        ToolCallAssert.assertThat(mcp.call(
                        "rule_proposal_create",
                        Map.of(
                                "source",
                                "reject_reasons",
                                "evidence",
                                EVIDENCE,
                                "evidenceCount",
                                3,
                                "change",
                                Map.of("target", "notes", "op", "add", "after", Map.of("word", "x")))))
                .isError(
                        "Unbekannter Wert für target: „notes“, erwartet einer von [hard_rule, plus, minus, title_pass, "
                                + "title_fail, "
                                + "title_override]");
    }

    @Test
    void decide_accepted_passesTheWordsFromTheChat() {
        given(proposals.decide("p1", new ProposalAnswer(true, DecisionChannel.CHAT, "Yes, do it")))
                .willReturn(RuleProposalFixture.create()
                        .withId("p1")
                        .accepted(DECIDED_AT, 2)
                        .build());

        ToolCallAssert.assertThat(mcp.call(
                        "rule_proposal_decide", Map.of("id", "p1", "decision", "accepted", "reason", "Yes, do it")))
                .containsJson("""
                        {"id": "p1", "status": "accepted", "appliedTo": 2}""");
    }

    @Test
    void decide_acceptedInPlace_saysSo() {
        given(proposals.decide("p1", new ProposalAnswer(true, DecisionChannel.CHAT, "Yes")))
                .willReturn(RuleProposalFixture.create()
                        .withId("p1")
                        .acceptedInPlace(DECIDED_AT)
                        .build());

        ToolCallAssert.assertThat(
                        mcp.call("rule_proposal_decide", Map.of("id", "p1", "decision", "accepted", "reason", "Yes")))
                .isJson("""
                        {"id": "p1", "createdAt": "2026-11-20T08:00:00Z", "source": "reject_reasons",
                         "evidence": "%s", "evidenceCount": 3,
                         "change": {"target": "hard_rule", "op": "add",
                                    "after": {"label": "Security clearance",
                                              "fail": "Swiss security clearance required", "countries": []}},
                         "status": "accepted", "decidedAt": "2026-11-21T08:00:00Z", "decidedVia": "chat",
                         "reason": "yes", "alreadyInPlace": true}""".formatted(EVIDENCE));
    }

    @Test
    void decide_rejected_passesTheReason() {
        given(proposals.decide("p1", new ProposalAnswer(false, DecisionChannel.CHAT, "Clearance is fine")))
                .willReturn(RuleProposalFixture.create()
                        .withId("p1")
                        .rejected(DECIDED_AT, "Clearance is fine")
                        .build());

        ToolCallAssert.assertThat(mcp.call(
                        "rule_proposal_decide",
                        Map.of("id", "p1", "decision", "rejected", "reason", "Clearance is fine")))
                .containsJson("""
                        {"id": "p1", "status": "rejected", "reason": "Clearance is fine", "decidedVia": "chat"}""");
    }

    @Test
    void decide_unknownDecision_isError() {
        ToolCallAssert.assertThat(mcp.call("rule_proposal_decide", Map.of("id", "p1", "decision", "maybe")))
                .isError("Unbekannte Entscheidung „maybe“, erwartet accepted oder rejected");
    }

    @Test
    void decide_unknownProposal_isError() {
        given(proposals.decide("p9", new ProposalAnswer(true, DecisionChannel.CHAT, null)))
                .willThrow(new UnknownProposalException("p9"));

        ToolCallAssert.assertThat(mcp.call("rule_proposal_decide", Map.of("id", "p9", "decision", "accepted")))
                .isError("Unbekannter Vorschlag „p9“");
    }
}
