package io.github.akolpako.jobscrawler.adapter.in.rest.proposal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ProblemAssert;
import io.github.akolpako.jobscrawler.application.port.in.proposal.ManageRuleProposalsUseCase;
import io.github.akolpako.jobscrawler.application.port.in.proposal.ProposalAnswer;
import io.github.akolpako.jobscrawler.application.port.in.proposal.UnknownProposalException;
import io.github.akolpako.jobscrawler.domain.fixture.RuleProposalFixture;
import io.github.akolpako.jobscrawler.domain.proposal.DecisionChannel;
import io.github.akolpako.jobscrawler.domain.proposal.ProposalRefusal;
import io.github.akolpako.jobscrawler.domain.proposal.ProposalStatus;
import io.github.akolpako.jobscrawler.domain.shared.IllegalTransitionException;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

@WebMvcTest(RuleProposalController.class)
class RuleProposalControllerTest {

    private static final Instant DECIDED_AT = Instant.parse("2026-11-21T08:00:00Z");

    @Autowired
    private MockMvcTester mvc;

    @MockitoBean
    private ManageRuleProposalsUseCase proposals;

    @Test
    void list_statuses_givesThoseWithTheirAnswers() {
        given(proposals.list(List.of(ProposalStatus.PENDING, ProposalStatus.ACCEPTED), 200))
                .willReturn(List.of(
                        RuleProposalFixture.create()
                                .withId("p2")
                                .withPrevious("p1")
                                .build(),
                        RuleProposalFixture.create()
                                .withId("p1")
                                .withChange(RuleProposalFixture.DROP_ENTWICKLER)
                                .accepted(DECIDED_AT, 4)
                                .build()));

        assertThat(mvc.get().uri("/api/rule-proposals?status=pending&status=accepted"))
                .hasStatusOk()
                .bodyJson()
                .isStrictlyEqualTo("""
                        [{"id": "p2", "createdAt": "2026-11-20T08:00:00Z", "source": "reject_reasons",
                          "evidence": "3 of 5 rejections in 30 days were for a required security clearance",
                          "evidenceCount": 3,
                          "change": {"target": "hard_rule", "op": "add", "key": null, "before": null,
                                     "after": {"key": null, "label": "Security clearance",
                                               "fail": "Swiss security clearance required", "unclear": null,
                                               "pass": null}},
                          "previous": "p1", "status": "pending", "decidedAt": null, "decidedVia": null,
                          "reason": null, "appliedTo": null, "alreadyInPlace": false},
                         {"id": "p1", "createdAt": "2026-11-20T08:00:00Z", "source": "reject_reasons",
                          "evidence": "3 of 5 rejections in 30 days were for a required security clearance",
                          "evidenceCount": 3,
                          "change": {"target": "title_pass", "op": "remove", "key": "entwickler",
                                     "before": "entwickler", "after": null},
                          "previous": null, "status": "accepted", "decidedAt": "2026-11-21T08:00:00Z",
                          "decidedVia": "chat", "reason": "yes", "appliedTo": 4, "alreadyInPlace": false}]""");
    }

    @Test
    void list_unknownStatus_isBadRequest() {
        ProblemAssert.assertThat(mvc.get().uri("/api/rule-proposals?status=maybe"))
                .isProblem(HttpStatus.BAD_REQUEST, "Unknown status 'maybe'");
    }

    @Test
    void decide_accepted_answersFromTheUi() {
        given(proposals.decide("p1", new ProposalAnswer(true, DecisionChannel.UI, null)))
                .willReturn(RuleProposalFixture.create()
                        .withId("p1")
                        .answeredInUi()
                        .acceptedInPlace(DECIDED_AT)
                        .build());

        assertThat(decide("p1", "{\"decision\": \"accepted\"}"))
                .hasStatusOk()
                .bodyJson()
                .isLenientlyEqualTo("""
                {"id": "p1", "status": "accepted", "decidedVia": "ui", "appliedTo": null, "alreadyInPlace": true}""");
    }

    @Test
    void decide_acceptedAfterTheRuleChanged_givesOutdated() {
        given(proposals.decide("p1", new ProposalAnswer(true, DecisionChannel.UI, null)))
                .willReturn(RuleProposalFixture.create()
                        .withId("p1")
                        .answeredInUi()
                        .outdated(DECIDED_AT)
                        .build());

        assertThat(decide("p1", "{\"decision\": \"accepted\"}"))
                .hasStatusOk()
                .bodyJson()
                .isLenientlyEqualTo("""
                {"id": "p1", "status": "outdated", "decidedAt": "2026-11-21T08:00:00Z", "decidedVia": "ui"}""");
    }

    @Test
    void decide_rejected_passesTheReason() {
        given(proposals.decide("p1", new ProposalAnswer(false, DecisionChannel.UI, "Not yet")))
                .willReturn(RuleProposalFixture.create()
                        .withId("p1")
                        .answeredInUi()
                        .rejected(DECIDED_AT, "Not yet")
                        .build());

        assertThat(decide("p1", "{\"decision\": \"rejected\", \"reason\": \"Not yet\"}"))
                .hasStatusOk()
                .bodyJson()
                .isLenientlyEqualTo("""
                        {"id": "p1", "status": "rejected", "reason": "Not yet", "decidedVia": "ui"}""");
    }

    @Test
    void decide_rejectedWithoutReason_isBadRequest() {
        given(proposals.decide("p1", new ProposalAnswer(false, DecisionChannel.UI, null)))
                .willThrow(new InvalidValueException(ProposalRefusal.REASON_NEEDED.with()));

        ProblemAssert.assertThat(decide("p1", "{\"decision\": \"rejected\"}"))
                .isProblem(HttpStatus.BAD_REQUEST, "A rejection needs the user's reason, in the user's words");
    }

    @Test
    void decide_unknownDecision_isBadRequest() {
        ProblemAssert.assertThat(decide("p1", "{\"decision\": \"maybe\"}"))
                .isProblem(HttpStatus.BAD_REQUEST, "Unknown decision 'maybe', expected accepted or rejected");
    }

    @Test
    void decide_answeredAlready_isConflict() {
        given(proposals.decide("p1", new ProposalAnswer(true, DecisionChannel.UI, null)))
                .willThrow(new IllegalTransitionException(ProposalRefusal.DECIDED.with("p1", "accepted")));

        ProblemAssert.assertThat(decide("p1", "{\"decision\": \"accepted\"}"))
                .isProblem(HttpStatus.CONFLICT, "Proposal p1 is accepted already");
    }

    @Test
    void decide_unknownProposal_isNotFound() {
        given(proposals.decide("p9", new ProposalAnswer(true, DecisionChannel.UI, null)))
                .willThrow(new UnknownProposalException("p9"));

        ProblemAssert.assertThat(decide("p9", "{\"decision\": \"accepted\"}"))
                .isProblem(HttpStatus.NOT_FOUND, "No proposal p9");
    }

    private MvcTestResult decide(String id, String body) {
        return mvc.post()
                .uri("/api/rule-proposals/{id}/decision", id)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body)
                .exchange();
    }
}
