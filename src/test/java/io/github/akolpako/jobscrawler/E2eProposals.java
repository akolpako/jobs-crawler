package io.github.akolpako.jobscrawler;

import io.github.akolpako.jobscrawler.application.port.out.proposal.RuleProposalRepository;
import io.github.akolpako.jobscrawler.domain.fixture.RuleProposalFixture;
import io.github.akolpako.jobscrawler.domain.proposal.ChangeOp;
import io.github.akolpako.jobscrawler.domain.proposal.ProposalSource;
import io.github.akolpako.jobscrawler.domain.proposal.RuleChange;
import io.github.akolpako.jobscrawler.domain.proposal.RuleProposal;
import io.github.akolpako.jobscrawler.domain.proposal.RuleTarget;
import io.github.akolpako.jobscrawler.domain.proposal.RuleValue;
import java.time.Instant;
import java.util.Objects;

/**
 * The proposals of the end-to-end tests ({@code ui/e2e/proposals.e2e.ts}), stored on request only, so the counts of
 * the other screens stay as {@link E2eData} leaves them. Three wait, on the example preset's rules: drop the pass word
 * {@code fullstack} (rejected once before on less evidence), make the hard rule Language reject more, and make the
 * minus Commute heavier, whose text the proposal quotes as it no longer is: accepting it finds it outdated.
 */
final class E2eProposals {

    private static final String LANGUAGE_FAIL = "German or French at B2 or above explicitly required";
    private static final String LANGUAGE_UNCLEAR = "The text is in German or French and states no language requirement";
    private static final String LANGUAGE_PASS =
            "English at work; German or French only as \"von Vorteil\" or \"nice to have\"";

    private final RuleProposalRepository proposals;

    E2eProposals(RuleProposalRepository proposals) {
        this.proposals = proposals;
    }

    void seed() {
        RuleChange dropFullstack = RuleChange.of(
                RuleTarget.TITLE_PASS, ChangeOp.REMOVE, "fullstack", new RuleValue.TitleWord("fullstack"), null);
        RuleProposal earlier = proposals.insert(RuleProposalFixture.create()
                .withCreatedAt(Instant.parse("2026-11-20T17:05:00Z"))
                .withSource(ProposalSource.TITLE_AUDIT)
                .withEvidence("Pass word \"fullstack\" lets 9 titles through, all with another pass word.")
                .withEvidenceCount(9)
                .withChange(dropFullstack)
                .answeredInUi()
                .rejected(Instant.parse("2026-11-20T17:09:00Z"), "Too few evaluated yet, ask again later")
                .build());
        proposals.insert(RuleProposalFixture.create()
                .withCreatedAt(Instant.parse("2026-11-25T21:20:00Z"))
                .withSource(ProposalSource.REJECT_REASONS)
                .withEvidence("You rejected 4 vacancies for Commute in 30 days, all with 3 office days in Zurich.")
                .withEvidenceCount(4)
                .withChange(RuleChange.of(
                        RuleTarget.MINUS,
                        ChangeOp.UPDATE,
                        "3",
                        new RuleValue.ScoredRuleValue(3, "Commute: 3 office days a week outside Bern", -1, "Commute"),
                        new RuleValue.ScoredRuleValue(3, "Commute: 3 office days a week outside Bern", -2, "Commute")))
                .build());
        proposals.insert(RuleProposalFixture.create()
                .withCreatedAt(Instant.parse("2026-11-25T22:24:00Z"))
                .withSource(ProposalSource.REJECT_REASONS)
                .withEvidence("You rejected 3 vacancies for Language in 30 days; all 3 list German among the "
                        + "requirements with no level.")
                .withEvidenceCount(3)
                .withChange(RuleChange.of(
                        RuleTarget.HARD_RULE,
                        ChangeOp.UPDATE,
                        "language",
                        new RuleValue.HardRuleValue(
                                "language", "Language", LANGUAGE_FAIL, LANGUAGE_UNCLEAR, LANGUAGE_PASS),
                        new RuleValue.HardRuleValue(
                                "language",
                                "Language",
                                LANGUAGE_FAIL + ", or listed among the requirements with no level at all",
                                LANGUAGE_UNCLEAR,
                                LANGUAGE_PASS)))
                .build());
        proposals.insert(RuleProposalFixture.create()
                .withCreatedAt(Instant.parse("2026-11-25T22:26:00Z"))
                .withSource(ProposalSource.TITLE_AUDIT)
                .withEvidence("Pass word \"fullstack\" lets 21 titles through, and every one of them also has "
                        + "another pass word. Of the 12 that were evaluated, all 12 were filtered out.")
                .withEvidenceCount(21)
                .withChange(dropFullstack)
                .withPrevious(Objects.requireNonNull(earlier.id()))
                .build());
    }
}
