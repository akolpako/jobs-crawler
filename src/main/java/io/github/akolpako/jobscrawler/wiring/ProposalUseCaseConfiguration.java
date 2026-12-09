package io.github.akolpako.jobscrawler.wiring;

import io.github.akolpako.jobscrawler.application.port.in.config.ConfigureUseCase;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.ManageCriteriaUseCase;
import io.github.akolpako.jobscrawler.application.port.out.proposal.RuleProposalRepository;
import io.github.akolpako.jobscrawler.application.proposal.RuleProposalService;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** The beans of the proposals to change the rules. */
@Configuration(proxyBeanMethods = false)
class ProposalUseCaseConfiguration {

    @Bean
    RuleProposalService ruleProposalService(
            RuleProposalRepository proposals, ManageCriteriaUseCase criteria, ConfigureUseCase configure, Clock clock) {
        return new RuleProposalService(proposals, criteria, configure, clock);
    }
}
