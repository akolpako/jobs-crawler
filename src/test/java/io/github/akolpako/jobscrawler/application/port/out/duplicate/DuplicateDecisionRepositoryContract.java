package io.github.akolpako.jobscrawler.application.port.out.duplicate;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.application.port.out.shared.Paging;
import io.github.akolpako.jobscrawler.application.port.out.shared.ResultPage;
import io.github.akolpako.jobscrawler.domain.duplicate.CandidateStanding;
import io.github.akolpako.jobscrawler.domain.duplicate.DuplicateDecision;
import io.github.akolpako.jobscrawler.domain.duplicate.JournalVerdict;
import io.github.akolpako.jobscrawler.domain.duplicate.PairRule;
import io.github.akolpako.jobscrawler.domain.duplicate.PairVerdict;
import io.github.akolpako.jobscrawler.domain.duplicate.ReferenceMatch;
import io.github.akolpako.jobscrawler.domain.duplicate.TitleMatch;
import io.github.akolpako.jobscrawler.domain.duplicate.UserVerdict;
import io.github.akolpako.jobscrawler.domain.fixture.DuplicateDecisionFixture;
import io.github.akolpako.jobscrawler.domain.fixture.PairSignalsFixture;
import io.github.akolpako.jobscrawler.domain.place.PlaceRelation;
import io.github.akolpako.jobscrawler.domain.shared.Actor;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;

public abstract class DuplicateDecisionRepositoryContract {

    private static final Instant EARLIER = Instant.parse("2026-11-14T07:00:00Z");
    private static final Instant LATER = Instant.parse("2026-11-14T09:00:00Z");
    private static final Instant LATEST = Instant.parse("2026-11-14T10:00:00Z");
    private static final Paging FIRST_PAGE = new Paging(0, 50);

    protected abstract DuplicateDecisionRepository repository();

    static Stream<Arguments> everyVerdictAndRule() {
        return Stream.of(
                Arguments.of(PairVerdict.MERGED, PairRule.STRONG_TEXT),
                Arguments.of(PairVerdict.MERGED, PairRule.STRONG_REFERENCE),
                Arguments.of(PairVerdict.MERGED_HIDDEN, PairRule.STRONG_TEXT),
                Arguments.of(PairVerdict.REPOSTED, PairRule.STRONG_TEXT),
                Arguments.of(PairVerdict.PARALLEL, PairRule.PARALLEL_PLACE),
                Arguments.of(PairVerdict.PARALLEL, PairRule.PARALLEL_VETO),
                Arguments.of(PairVerdict.PARALLEL, PairRule.SIMILAR_TEXT),
                Arguments.of(PairVerdict.DOUBTFUL, PairRule.SIMILAR_TEXT),
                Arguments.of(PairVerdict.DOUBTFUL, PairRule.SIMILAR_TITLE),
                Arguments.of(PairVerdict.NONE, PairRule.NONE_BELOW),
                Arguments.of(PairVerdict.NONE, PairRule.NONE_SHORT_TEXT),
                Arguments.of(PairVerdict.NONE, PairRule.NONE_PLACE),
                Arguments.of(PairVerdict.NONE, PairRule.NONE_VETO));
    }

    @ParameterizedTest
    @MethodSource("everyVerdictAndRule")
    void findByVacancy_checked_readsItBack(PairVerdict verdict, PairRule rule) {
        DuplicateDecision decision =
                DuplicateDecisionFixture.checked().withVerdict(verdict, rule).build();
        repository().insert(decision);

        var found = repository().findByVacancy("vacancy-1");

        assertThat(found).containsExactly(decision);
    }

    @Test
    void findByVacancy_checkedWithEverySignal_readsItBack() {
        DuplicateDecision decision = DuplicateDecisionFixture.checked()
                .withSignals(PairSignalsFixture.create()
                        .withContainment(0.42)
                        .withLengthRatio(0.7)
                        .withTitle(TitleMatch.COMPATIBLE)
                        .withLevelConflict()
                        .withPlace(PlaceRelation.SAME_REGION)
                        .withReference(ReferenceMatch.DIFFERS))
                .withStanding(CandidateStanding.sameSite(true, CandidateStanding.Status.REJECTED))
                .withVerdict(PairVerdict.NONE, PairRule.NONE_BELOW)
                .build();
        repository().insert(decision);

        var found = repository().findByVacancy("vacancy-1");

        assertThat(found).containsExactly(decision);
    }

    @ParameterizedTest
    @EnumSource(UserVerdict.class)
    void findByVacancy_userCall_readsItBack(UserVerdict verdict) {
        DuplicateDecision decision = DuplicateDecisionFixture.byUser(verdict).build();
        repository().insert(decision);

        var found = repository().findByVacancy("vacancy-1");

        assertThat(found).containsExactly(decision);
    }

    @Test
    void findByVacancy_agentPassingOnTheUser_readsItBack() {
        DuplicateDecision decision = DuplicateDecisionFixture.byUser(UserVerdict.SPLIT)
                .withBy(Actor.AGENT)
                .build();
        repository().insert(decision);

        var found = repository().findByVacancy("vacancy-1");

        assertThat(found).containsExactly(decision);
    }

    @Test
    void findByVacancy_eitherSideOfThePair_oldestFirst() {
        DuplicateDecision later =
                DuplicateDecisionFixture.byUser(UserVerdict.SPLIT).build();
        DuplicateDecision earlier = DuplicateDecisionFixture.checked()
                .withAt(EARLIER)
                .withPair("vacancy-2", "vacancy-1")
                .build();
        repository().insert(later);
        repository().insert(earlier);

        var found = repository().findByVacancy("vacancy-1");

        assertThat(found).containsExactly(earlier, later);
    }

    @Test
    void findByVacancy_otherPair_isLeftOut() {
        repository()
                .insert(DuplicateDecisionFixture.checked()
                        .withPair("vacancy-3", "vacancy-2")
                        .build());

        var found = repository().findByVacancy("vacancy-1");

        assertThat(found).isEmpty();
    }

    @Test
    void insert_samePairTwice_keepsBoth() {
        DuplicateDecision decision = DuplicateDecisionFixture.checked().build();
        repository().insert(decision);

        repository().insert(decision);

        assertThat(repository().findByVacancy("vacancy-1")).hasSize(2);
    }

    @Test
    void findByPairKeys_twoPairs_oldestFirstWithoutOtherPairs() {
        DuplicateDecision later =
                DuplicateDecisionFixture.byUser(UserVerdict.SPLIT).withAt(LATER).build();
        DuplicateDecision earlier = DuplicateDecisionFixture.checked()
                .withAt(EARLIER)
                .withPair("vacancy-3", "vacancy-4")
                .build();
        repository().insert(later);
        repository().insert(earlier);
        repository()
                .insert(DuplicateDecisionFixture.checked()
                        .withPair("vacancy-1", "vacancy-3")
                        .build());

        var found = repository().findByPairKeys(List.of("vacancy-1:vacancy-2", "vacancy-3:vacancy-4"));

        assertThat(found).containsExactly(earlier, later);
    }

    @Test
    void findByPairKeys_none_findsNothing() {
        repository().insert(DuplicateDecisionFixture.checked().build());

        var found = repository().findByPairKeys(List.of());

        assertThat(found).isEmpty();
    }

    @Test
    void findLatestOfPairs_pairDecidedTwice_isListedByItsLatestEntry() {
        repository()
                .insert(DuplicateDecisionFixture.checked()
                        .withVerdict(PairVerdict.DOUBTFUL, PairRule.SIMILAR_TEXT)
                        .build());
        DuplicateDecision merged = DuplicateDecisionFixture.byUser(UserVerdict.MERGED)
                .withAt(LATER)
                .withPair("vacancy-2", "vacancy-1")
                .build();
        repository().insert(merged);

        ResultPage<DuplicateDecision> found = repository().findLatestOfPairs(Set.of(), FIRST_PAGE);

        assertThat(found.items()).containsExactly(merged);
        assertThat(found.total()).isEqualTo(1);
    }

    @Test
    void findLatestOfPairs_verdict_filtersByTheLatestEntry() {
        repository()
                .insert(DuplicateDecisionFixture.checked()
                        .withVerdict(PairVerdict.DOUBTFUL, PairRule.SIMILAR_TEXT)
                        .build());
        repository()
                .insert(DuplicateDecisionFixture.byUser(UserVerdict.NOT_DUPLICATE)
                        .withAt(LATER)
                        .build());
        DuplicateDecision doubtful = DuplicateDecisionFixture.checked()
                .withPair("vacancy-3", "vacancy-4")
                .withVerdict(PairVerdict.DOUBTFUL, PairRule.SIMILAR_TITLE)
                .build();
        repository().insert(doubtful);

        ResultPage<DuplicateDecision> found =
                repository().findLatestOfPairs(Set.of(JournalVerdict.DOUBTFUL), FIRST_PAGE);

        assertThat(found.items()).containsExactly(doubtful);
        assertThat(found.total()).isEqualTo(1);
    }

    @Test
    void findLatestOfPairs_merged_takesTheMergesOfTheServerAndOfTheUser() {
        DuplicateDecision bySystem = DuplicateDecisionFixture.checked().build();
        DuplicateDecision byUser = DuplicateDecisionFixture.byUser(UserVerdict.MERGED)
                .withAt(LATER)
                .withPair("vacancy-3", "vacancy-4")
                .build();
        repository().insert(bySystem);
        repository().insert(byUser);
        repository()
                .insert(DuplicateDecisionFixture.checked()
                        .withPair("vacancy-5", "vacancy-6")
                        .withVerdict(PairVerdict.NONE, PairRule.NONE_BELOW)
                        .build());

        var found = repository().findLatestOfPairs(Set.of(JournalVerdict.MERGED), FIRST_PAGE);

        assertThat(found.items()).containsExactly(byUser, bySystem);
    }

    @Test
    void findLatestOfPairs_secondPage_newestFirstWithTheTotal() {
        repository().insert(DuplicateDecisionFixture.checked().withAt(EARLIER).build());
        DuplicateDecision middle = DuplicateDecisionFixture.checked()
                .withAt(LATER)
                .withPair("vacancy-3", "vacancy-4")
                .build();
        repository().insert(middle);
        repository()
                .insert(DuplicateDecisionFixture.checked()
                        .withAt(LATEST)
                        .withPair("vacancy-5", "vacancy-6")
                        .build());

        ResultPage<DuplicateDecision> found = repository().findLatestOfPairs(Set.of(), new Paging(1, 1));

        assertThat(found.items()).containsExactly(middle);
        assertThat(found.total()).isEqualTo(3);
    }

    @Test
    void countLatestOfPairs_countsEveryPairByItsLatestEntry() {
        repository()
                .insert(DuplicateDecisionFixture.checked()
                        .withVerdict(PairVerdict.DOUBTFUL, PairRule.SIMILAR_TEXT)
                        .build());
        repository()
                .insert(DuplicateDecisionFixture.byUser(UserVerdict.NOT_DUPLICATE)
                        .withAt(LATER)
                        .withPair("vacancy-2", "vacancy-1")
                        .build());
        repository()
                .insert(DuplicateDecisionFixture.checked()
                        .withPair("vacancy-3", "vacancy-4")
                        .build());
        repository()
                .insert(DuplicateDecisionFixture.byUser(UserVerdict.MERGED)
                        .withPair("vacancy-5", "vacancy-6")
                        .build());

        Map<JournalVerdict, Long> counts = repository().countLatestOfPairs();

        assertThat(counts)
                .containsExactlyInAnyOrderEntriesOf(
                        Map.of(JournalVerdict.NOT_DUPLICATE, 1L, JournalVerdict.MERGED, 2L));
    }

    @Test
    void countLatestOfPairs_emptyJournal_countsNothing() {
        assertThat(repository().countLatestOfPairs()).isEmpty();
    }

    @Test
    void findLatestOfPairs_emptyJournal_findsNothing() {
        ResultPage<DuplicateDecision> found = repository().findLatestOfPairs(Set.of(), FIRST_PAGE);

        assertThat(found.items()).isEmpty();
        assertThat(found.total()).isZero();
    }
}
