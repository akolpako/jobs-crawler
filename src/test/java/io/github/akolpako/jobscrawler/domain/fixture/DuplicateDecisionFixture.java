package io.github.akolpako.jobscrawler.domain.fixture;

import io.github.akolpako.jobscrawler.domain.duplicate.CandidateStanding;
import io.github.akolpako.jobscrawler.domain.duplicate.DuplicateDecision;
import io.github.akolpako.jobscrawler.domain.duplicate.PairDecision;
import io.github.akolpako.jobscrawler.domain.duplicate.PairRule;
import io.github.akolpako.jobscrawler.domain.duplicate.PairVerdict;
import io.github.akolpako.jobscrawler.domain.duplicate.UserVerdict;
import io.github.akolpako.jobscrawler.domain.shared.Actor;
import java.time.Instant;

/**
 * An entry of the journal of duplicates on {@code vacancy-1} and {@code vacancy-2} at 08:00 on 14 November 2026:
 * {@link #checked()} the merge of one vacancy on two sites in run {@code run-1} with threshold 0.9, {@link #byUser}
 * a call of the user.
 */
public final class DuplicateDecisionFixture {

    private Instant at = Instant.parse("2026-11-14T08:00:00Z");
    private String vacancyId = "vacancy-1";
    private String otherId = "vacancy-2";
    private PairVerdict verdict = PairVerdict.MERGED;
    private PairRule rule = PairRule.STRONG_TEXT;
    private PairSignalsFixture signals = PairSignalsFixture.create();
    private CandidateStanding standing = CandidateStanding.otherSite(CandidateStanding.Status.OPEN);
    private Actor by = Actor.USER;
    private UserVerdict userVerdict = UserVerdict.MERGED;
    private final boolean checked;

    private DuplicateDecisionFixture(boolean checked) {
        this.checked = checked;
    }

    public static DuplicateDecisionFixture checked() {
        return new DuplicateDecisionFixture(true);
    }

    public static DuplicateDecisionFixture byUser(UserVerdict verdict) {
        DuplicateDecisionFixture fixture = new DuplicateDecisionFixture(false);
        fixture.userVerdict = verdict;
        return fixture;
    }

    public DuplicateDecisionFixture withAt(Instant at) {
        this.at = at;
        return this;
    }

    public DuplicateDecisionFixture withPair(String vacancyId, String otherId) {
        this.vacancyId = vacancyId;
        this.otherId = otherId;
        return this;
    }

    public DuplicateDecisionFixture withVerdict(PairVerdict verdict, PairRule rule) {
        this.verdict = verdict;
        this.rule = rule;
        return this;
    }

    public DuplicateDecisionFixture withSignals(PairSignalsFixture signals) {
        this.signals = signals;
        return this;
    }

    public DuplicateDecisionFixture withStanding(CandidateStanding standing) {
        this.standing = standing;
        return this;
    }

    public DuplicateDecisionFixture withBy(Actor by) {
        this.by = by;
        return this;
    }

    public DuplicateDecision build() {
        DuplicateDecision.Call call = checked
                ? new DuplicateDecision.Checked(
                        "run-1", new PairDecision(verdict, rule, signals.build()), standing, 0.9)
                : new DuplicateDecision.UserCall(by, userVerdict);
        return new DuplicateDecision(at, vacancyId, otherId, call);
    }
}
