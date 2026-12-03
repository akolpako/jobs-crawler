package io.github.akolpako.jobscrawler.application.proposal;

import io.github.akolpako.jobscrawler.application.port.in.config.ConfigureUseCase;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.CriteriaNotConfiguredException;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.ManageCriteriaUseCase;
import io.github.akolpako.jobscrawler.application.port.in.proposal.ManageRuleProposalsUseCase;
import io.github.akolpako.jobscrawler.application.port.in.proposal.ProposalAnswer;
import io.github.akolpako.jobscrawler.application.port.in.proposal.ProposalDraft;
import io.github.akolpako.jobscrawler.application.port.in.proposal.UnknownProposalException;
import io.github.akolpako.jobscrawler.application.port.in.shared.SettingsNotConfiguredException;
import io.github.akolpako.jobscrawler.application.port.out.proposal.DuplicateProposalException;
import io.github.akolpako.jobscrawler.application.port.out.proposal.RuleProposalRepository;
import io.github.akolpako.jobscrawler.application.shared.OptimisticRetry;
import io.github.akolpako.jobscrawler.domain.config.Settings;
import io.github.akolpako.jobscrawler.domain.config.TitleRules;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria;
import io.github.akolpako.jobscrawler.domain.evaluation.CriteriaVersion;
import io.github.akolpako.jobscrawler.domain.proposal.ChangeOutcome;
import io.github.akolpako.jobscrawler.domain.proposal.Decision;
import io.github.akolpako.jobscrawler.domain.proposal.ProposalStatus;
import io.github.akolpako.jobscrawler.domain.proposal.RuleChange;
import io.github.akolpako.jobscrawler.domain.proposal.RuleProposal;
import io.github.akolpako.jobscrawler.domain.shared.IllegalTransitionException;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.time.Clock;
import java.util.Collection;
import java.util.List;
import java.util.Objects;

/**
 * An accepted change is applied first and the proposal written after, inside one retried block: when another
 * instance saved the criteria or settings in between, the save loses, the block reads everything again and finds the
 * change in place, the rule changed otherwise (outdated) or the proposal decided. A server stopped between the two
 * writes leaves the proposal waiting with its change applied; accepting it again finds it in place.
 */
public class RuleProposalService implements ManageRuleProposalsUseCase {

    private final RuleProposalRepository proposals;
    private final ManageCriteriaUseCase criteria;
    private final ConfigureUseCase configure;
    private final Clock clock;

    public RuleProposalService(
            RuleProposalRepository proposals, ManageCriteriaUseCase criteria, ConfigureUseCase configure, Clock clock) {
        this.proposals = proposals;
        this.criteria = criteria;
        this.configure = configure;
        this.clock = clock;
    }

    @Override
    public List<RuleProposal> list(Collection<ProposalStatus> statuses, int limit) {
        if (limit < 1) {
            throw new InvalidValueException("limit must be at least 1");
        }
        return proposals.findAll(statuses, limit);
    }

    @Override
    public RuleProposal create(ProposalDraft draft) {
        RuleChange change = draft.change();
        if (!fitsNow(change)) {
            throw new InvalidValueException("The change does not fit the rules as they are now: before is not the "
                    + "rule as it is, or the rule to add is there already. Read the rules again and propose anew");
        }
        RuleProposal proposed =
                RuleProposal.propose(clock.instant(), draft.source(), draft.evidence(), draft.evidenceCount(), change);
        RuleProposal proposal = RuleProposal.previousOf(
                        proposals.findByChange(change.fingerprint()), draft.evidenceCount())
                .map(proposed::repeating)
                .orElse(proposed);
        try {
            return proposals.insert(proposal);
        } catch (DuplicateProposalException e) {
            throw new IllegalTransitionException(RuleProposal.waiting(null));
        }
    }

    @Override
    public RuleProposal decide(String id, ProposalAnswer answer) {
        return OptimisticRetry.call(() -> {
            RuleProposal proposal = proposals.findById(id).orElseThrow(() -> new UnknownProposalException(id));
            Decision decision = new Decision(clock.instant(), answer.via(), answer.reason());
            RuleProposal decided = answer.accepted() ? accept(proposal, decision) : proposal.reject(decision);
            return proposals.update(decided);
        });
    }

    private RuleProposal accept(RuleProposal proposal, Decision decision) {
        proposal.requirePending();
        return proposal.change().target().titleRule()
                ? acceptTitleRule(proposal, decision)
                : acceptCriterion(proposal, decision);
    }

    private RuleProposal acceptCriterion(RuleProposal proposal, Decision decision) {
        CriteriaVersion active = criteria.active().orElseThrow(CriteriaNotConfiguredException::new);
        return switch (proposal.change().applyTo(active.criteria())) {
            case ChangeOutcome.Changed<Criteria> changed ->
                proposal.accept(
                        decision,
                        criteria.saveOver(active.version(), changed.rules())
                                .version()
                                .version());
            case ChangeOutcome.InPlace<Criteria> inPlace -> proposal.acceptInPlace(decision);
            case ChangeOutcome.Outdated<Criteria> outdated -> proposal.outdate(decision);
        };
    }

    private RuleProposal acceptTitleRule(RuleProposal proposal, Decision decision) {
        Settings settings = configure.settings().orElseThrow(SettingsNotConfiguredException::new);
        return switch (proposal.change().applyTo(settings.titleRules())) {
            case ChangeOutcome.Changed<TitleRules> changed -> {
                Settings saved = configure.saveSettings(settings.withTitleRules(changed.rules()));
                yield proposal.accept(decision, Objects.requireNonNull(saved.version(), "stored settings"));
            }
            case ChangeOutcome.InPlace<TitleRules> inPlace -> proposal.acceptInPlace(decision);
            case ChangeOutcome.Outdated<TitleRules> outdated -> proposal.outdate(decision);
        };
    }

    private boolean fitsNow(RuleChange change) {
        if (change.target().titleRule()) {
            Settings settings = configure.settings().orElseThrow(SettingsNotConfiguredException::new);
            return change.applyTo(settings.titleRules()) instanceof ChangeOutcome.Changed;
        }
        CriteriaVersion active = criteria.active().orElseThrow(CriteriaNotConfiguredException::new);
        return change.applyTo(active.criteria()) instanceof ChangeOutcome.Changed;
    }
}
