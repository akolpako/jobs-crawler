package io.github.akolpako.jobscrawler.application.port.in.proposal;

import io.github.akolpako.jobscrawler.application.port.in.evaluation.CriteriaNotConfiguredException;
import io.github.akolpako.jobscrawler.application.port.in.shared.SettingsNotConfiguredException;
import io.github.akolpako.jobscrawler.domain.proposal.ProposalStatus;
import io.github.akolpako.jobscrawler.domain.proposal.RuleProposal;
import io.github.akolpako.jobscrawler.domain.shared.IllegalTransitionException;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.util.Collection;
import java.util.List;

/**
 * The agent proposes changes to the criteria and to the title rules from the statistics; the user answers each.
 * An accepted change is saved as the user's own edit would be: the criteria get a new version and send the evaluated
 * vacancies back to evaluation, the title rules are saved in the settings.
 */
public interface ManageRuleProposalsUseCase {

    /**
     * Newest first.
     *
     * @param statuses the statuses to list; empty for all
     * @param limit    at most this many, 1 or more
     */
    List<RuleProposal> list(Collection<ProposalStatus> statuses, int limit);

    /**
     * Stores a proposal waiting for the user. A repeat is refused while a proposal of the same change waits, and after
     * a rejection until the evidence has at least doubled; a repeat after that refers to the rejected one.
     *
     * @throws InvalidValueException            when the change does not fit the rules as they are now: its
     *                                          {@code before} is not the rule, or the rule to add is there already
     * @throws IllegalTransitionException       when the proposal repeats one too soon
     * @throws CriteriaNotConfiguredException   for a change of the criteria before any are saved
     * @throws SettingsNotConfiguredException   for a change of the title rules before the settings are
     */
    RuleProposal create(ProposalDraft draft);

    /**
     * Records the user's answer. An accepted change is applied; when its rule changed since the proposal, nothing is
     * applied and the proposal becomes outdated.
     *
     * @throws UnknownProposalException   when no proposal has the id
     * @throws IllegalTransitionException when the proposal is decided already
     * @throws InvalidValueException      for a rejection without a reason, or an accepted change the criteria refuse
     */
    RuleProposal decide(String id, ProposalAnswer answer);
}
