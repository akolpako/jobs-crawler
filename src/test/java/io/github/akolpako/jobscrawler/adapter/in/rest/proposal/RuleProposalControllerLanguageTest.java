package io.github.akolpako.jobscrawler.adapter.in.rest.proposal;

import static org.mockito.BDDMockito.given;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ProblemAssert;
import io.github.akolpako.jobscrawler.application.port.in.config.MainLanguageQuery;
import io.github.akolpako.jobscrawler.application.port.in.proposal.ManageRuleProposalsUseCase;
import io.github.akolpako.jobscrawler.application.port.in.proposal.ProposalAnswer;
import io.github.akolpako.jobscrawler.domain.proposal.DecisionChannel;
import io.github.akolpako.jobscrawler.domain.proposal.ProposalRefusal;
import io.github.akolpako.jobscrawler.domain.shared.IllegalTransitionException;
import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

@WebMvcTest(RuleProposalController.class)
class RuleProposalControllerLanguageTest {

    @Autowired
    private MockMvcTester mvc;

    @MockitoBean
    private ManageRuleProposalsUseCase proposals;

    @MockitoBean
    private MainLanguageQuery language;

    @Test
    void decide_decidedAlready_answersConflictInRussian() {
        given(language.mainLanguage()).willReturn(MainLanguage.RU);
        given(proposals.decide("p1", new ProposalAnswer(true, DecisionChannel.UI, null)))
                .willThrow(new IllegalTransitionException(ProposalRefusal.DECIDED.with("p1", "accepted")));

        ProblemAssert.assertThat(mvc.post()
                        .uri("/api/rule-proposals/p1/decision")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\": \"accepted\"}"))
                .isProblem(HttpStatus.CONFLICT, "Предложение p1 уже в статусе accepted");
    }
}
