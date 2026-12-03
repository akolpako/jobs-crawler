package io.github.akolpako.jobscrawler.application.duplicate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import io.github.akolpako.jobscrawler.application.fake.FakeDuplicateDecisionRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeVacancyRepository;
import io.github.akolpako.jobscrawler.application.fake.StoredVacancies;
import io.github.akolpako.jobscrawler.application.port.in.duplicate.DuplicatePair;
import io.github.akolpako.jobscrawler.application.port.in.duplicate.RelatedVacancy;
import io.github.akolpako.jobscrawler.application.port.in.duplicate.VacancyComparison;
import io.github.akolpako.jobscrawler.application.port.in.vacancy.UnknownVacancyException;
import io.github.akolpako.jobscrawler.application.port.out.shared.Paging;
import io.github.akolpako.jobscrawler.domain.duplicate.DuplicateDecision;
import io.github.akolpako.jobscrawler.domain.duplicate.JournalVerdict;
import io.github.akolpako.jobscrawler.domain.duplicate.PairRule;
import io.github.akolpako.jobscrawler.domain.duplicate.PairVerdict;
import io.github.akolpako.jobscrawler.domain.duplicate.TextChunk;
import io.github.akolpako.jobscrawler.domain.duplicate.UserVerdict;
import io.github.akolpako.jobscrawler.domain.evaluation.Band;
import io.github.akolpako.jobscrawler.domain.fixture.DuplicateDecisionFixture;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyFixture;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import io.github.akolpako.jobscrawler.domain.vacancy.DuplicateLink;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class DuplicateQueryServiceTest {

    private static final Instant MONDAY = Instant.parse("2026-11-16T08:00:00Z");
    private static final Instant TUESDAY = Instant.parse("2026-11-17T08:00:00Z");
    private static final Instant WEDNESDAY = Instant.parse("2026-11-18T08:00:00Z");
    private static final Instant THURSDAY = Instant.parse("2026-11-19T08:00:00Z");
    private static final Paging FIRST_PAGE = new Paging(0, 50);
    private static final String GONE_ID = "0123456789abcdef01234567";

    private final FakeVacancyRepository vacancies = new FakeVacancyRepository();
    private final FakeDuplicateDecisionRepository decisions = new FakeDuplicateDecisionRepository();
    private final DuplicateQueryService service = new DuplicateQueryService(vacancies, decisions);

    private Vacancy foundOn(Instant discoveredAt) {
        return StoredVacancies.store(
                vacancies,
                VacancyFixture.create().withDiscoveredAt(discoveredAt).rated(Band.GREEN, 1));
    }

    private Vacancy linkedTo(Vacancy earlier, DuplicateLink.Kind kind, Instant discoveredAt) {
        return StoredVacancies.store(
                vacancies,
                VacancyFixture.create()
                        .withDiscoveredAt(discoveredAt)
                        .withSource("linkedin")
                        .fetched()
                        .withDuplicateOf(new DuplicateLink(id(earlier), 0.74, kind)));
    }

    private Vacancy mergedInto(Vacancy primary, Instant discoveredAt) {
        return StoredVacancies.store(
                vacancies,
                VacancyFixture.create()
                        .withDiscoveredAt(discoveredAt)
                        .withSource("swissdevjobs")
                        .merged(id(primary)));
    }

    private Vacancy withText(String text) {
        return StoredVacancies.store(
                vacancies, VacancyFixture.create().withText(text).fetched());
    }

    private DuplicateDecision recorded(DuplicateDecisionFixture fixture) {
        DuplicateDecision decision = fixture.build();
        decisions.insert(decision);
        return decision;
    }

    private static String id(Vacancy vacancy) {
        return Objects.requireNonNull(vacancy.id());
    }

    @Nested
    class Pairs {

        @Test
        void pairs_userDecidedLast_carriesTheLatestCheckAndBothVacancies() {
            Vacancy earlier = foundOn(MONDAY);
            Vacancy later = linkedTo(earlier, DuplicateLink.Kind.DOUBTFUL, TUESDAY);
            DuplicateDecision checked = recorded(DuplicateDecisionFixture.checked()
                    .withAt(TUESDAY)
                    .withPair(id(later), id(earlier))
                    .withVerdict(PairVerdict.DOUBTFUL, PairRule.SIMILAR_TEXT));
            DuplicateDecision merged = recorded(DuplicateDecisionFixture.byUser(UserVerdict.MERGED)
                    .withAt(WEDNESDAY)
                    .withPair(id(later), id(earlier)));

            var found = service.pairs(Set.of(), FIRST_PAGE);

            assertThat(found.items()).singleElement().satisfies(pair -> {
                assertThat(pair.decision()).isEqualTo(merged);
                assertThat(pair.checked()).isEqualTo(checked);
                assertThat(pair.vacancy()).extracting(Vacancy::id).isEqualTo(id(later));
                assertThat(pair.other()).extracting(Vacancy::id).isEqualTo(id(earlier));
            });
        }

        @Test
        void pairs_onlyTheUserDecided_hasNoCheck() {
            Vacancy earlier = foundOn(MONDAY);
            Vacancy later = foundOn(TUESDAY);
            recorded(DuplicateDecisionFixture.byUser(UserVerdict.MERGED).withPair(id(later), id(earlier)));

            var found = service.pairs(Set.of(), FIRST_PAGE);

            assertThat(found.items())
                    .singleElement()
                    .extracting(DuplicatePair::checked)
                    .isNull();
        }

        @Test
        void pairs_vacancyNoLongerStored_isLeftEmpty() {
            Vacancy earlier = foundOn(MONDAY);
            recorded(DuplicateDecisionFixture.checked().withPair(GONE_ID, id(earlier)));

            var found = service.pairs(Set.of(), FIRST_PAGE);

            assertThat(found.items()).singleElement().satisfies(pair -> {
                assertThat(pair.vacancy()).isNull();
                assertThat(pair.other()).extracting(Vacancy::id).isEqualTo(id(earlier));
            });
        }

        @Test
        void pairs_verdict_keepsThePairsWithIt() {
            recorded(DuplicateDecisionFixture.checked().withVerdict(PairVerdict.NONE, PairRule.NONE_BELOW));
            DuplicateDecision doubtful = recorded(DuplicateDecisionFixture.checked()
                    .withPair("vacancy-3", "vacancy-4")
                    .withVerdict(PairVerdict.DOUBTFUL, PairRule.SIMILAR_TITLE));

            var found = service.pairs(Set.of(JournalVerdict.DOUBTFUL), FIRST_PAGE);

            assertThat(found.items()).extracting(DuplicatePair::decision).containsExactly(doubtful);
            assertThat(found.total()).isEqualTo(1);
        }
    }

    @Nested
    class Decisions {

        @Test
        void decisions_withoutOther_listsEveryPairOfTheVacancy() {
            DuplicateDecision first =
                    recorded(DuplicateDecisionFixture.checked().withAt(MONDAY));
            DuplicateDecision second =
                    recorded(DuplicateDecisionFixture.checked().withAt(TUESDAY).withPair("vacancy-3", "vacancy-1"));

            var found = service.decisions("vacancy-1", null);

            assertThat(found).containsExactly(first, second);
        }

        @Test
        void decisions_withOther_listsThatPairOnly() {
            DuplicateDecision first =
                    recorded(DuplicateDecisionFixture.checked().withAt(MONDAY));
            recorded(DuplicateDecisionFixture.checked().withAt(TUESDAY).withPair("vacancy-3", "vacancy-1"));
            DuplicateDecision split = recorded(DuplicateDecisionFixture.byUser(UserVerdict.SPLIT)
                    .withAt(WEDNESDAY)
                    .withPair("vacancy-2", "vacancy-1"));

            var found = service.decisions("vacancy-1", "vacancy-2");

            assertThat(found).containsExactly(first, split);
        }
    }

    @Nested
    class Related {

        @ParameterizedTest
        @ValueSource(ints = {0, 1, 2})
        void related_linkToAVacancyMergedLater_isOneGroupFromEveryMember(int start) {
            Vacancy primary = foundOn(MONDAY);
            Vacancy merged = mergedInto(primary, TUESDAY);
            Vacancy linked = linkedTo(merged, DuplicateLink.Kind.REPOSTED, WEDNESDAY);
            List<String> members = List.of(id(primary), id(merged), id(linked));

            List<RelatedVacancy> group = service.related(members.get(start));

            assertThat(group).extracting(member -> member.vacancy().id()).containsExactlyElementsOf(members);
        }

        @Test
        void related_chainOfLinks_reachesBothWays() {
            Vacancy first = foundOn(MONDAY);
            Vacancy second = linkedTo(first, DuplicateLink.Kind.PARALLEL, TUESDAY);
            Vacancy third = linkedTo(second, DuplicateLink.Kind.DOUBTFUL, WEDNESDAY);
            foundOn(THURSDAY);

            List<RelatedVacancy> group = service.related(id(second));

            assertThat(group)
                    .extracting(
                            member -> member.vacancy().id(),
                            member -> member.tiedTo().orElse(null))
                    .containsExactly(
                            tuple(id(first), null), tuple(id(second), id(first)), tuple(id(third), id(second)));
        }

        @Test
        void related_tieWithEntries_carriesItsLatestEntry() {
            Vacancy primary = foundOn(MONDAY);
            Vacancy merged = mergedInto(primary, TUESDAY);
            recorded(DuplicateDecisionFixture.checked()
                    .withAt(TUESDAY)
                    .withPair(id(merged), id(primary))
                    .withVerdict(PairVerdict.DOUBTFUL, PairRule.SIMILAR_TEXT));
            DuplicateDecision byUser = recorded(DuplicateDecisionFixture.byUser(UserVerdict.MERGED)
                    .withAt(WEDNESDAY)
                    .withPair(id(merged), id(primary)));

            List<RelatedVacancy> group = service.related(id(primary));

            assertThat(group).extracting(RelatedVacancy::decision).containsExactly(null, byUser);
        }

        @Test
        void related_linkMadeBeforeTheJournal_hasNoEntry() {
            Vacancy earlier = foundOn(MONDAY);
            Vacancy later = linkedTo(earlier, DuplicateLink.Kind.DOUBTFUL, TUESDAY);

            List<RelatedVacancy> group = service.related(id(later));

            assertThat(group)
                    .extracting(member -> member.vacancy().id(), RelatedVacancy::decision)
                    .containsExactly(tuple(id(earlier), null), tuple(id(later), null));
        }

        @Test
        void related_alone_isOnlyItself() {
            Vacancy vacancy = foundOn(MONDAY);

            List<RelatedVacancy> group = service.related(id(vacancy));

            assertThat(group).extracting(member -> member.vacancy().id()).containsExactly(id(vacancy));
        }

        @Test
        void related_linkToAVacancyNoLongerStored_isPassedOver() {
            Vacancy vacancy = StoredVacancies.store(
                    vacancies,
                    VacancyFixture.create()
                            .fetched()
                            .withDuplicateOf(new DuplicateLink(GONE_ID, 0.74, DuplicateLink.Kind.DOUBTFUL)));

            List<RelatedVacancy> group = service.related(id(vacancy));

            assertThat(group).extracting(member -> member.vacancy().id()).containsExactly(id(vacancy));
        }

        @Test
        void related_unknownVacancy_isRefused() {
            assertThatThrownBy(() -> service.related(GONE_ID)).isInstanceOf(UnknownVacancyException.class);
        }
    }

    @Nested
    class Compare {

        @Test
        void compare_twoTexts_marksTheirChunks() {
            Vacancy one = withText("We build Java payment systems.");
            Vacancy other = withText("Java payment systems in Bern");

            VacancyComparison comparison = service.compare(id(one), id(other));

            assertThat(comparison.texts().chunks())
                    .containsExactly(
                            new TextChunk(0, 8, TextChunk.Kind.OWN), new TextChunk(9, 29, TextChunk.Kind.COMMON));
            assertThat(comparison.other()).extracting(Vacancy::id).isEqualTo(id(other));
        }

        @Test
        void compare_vacancyWithoutText_hasNoChunks() {
            Vacancy discovered =
                    StoredVacancies.store(vacancies, VacancyFixture.create().discovered());
            Vacancy other = withText("Java payment systems in Bern");

            VacancyComparison comparison = service.compare(id(discovered), id(other));

            assertThat(comparison.texts().chunks()).isEmpty();
        }

        @Test
        void compare_itself_isRefused() {
            Vacancy vacancy = withText("Java payment systems in Bern");

            assertThatThrownBy(() -> service.compare(id(vacancy), id(vacancy)))
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessageContaining("not itself");
        }

        @Test
        void compare_unknownVacancy_isRefused() {
            Vacancy vacancy = withText("Java payment systems in Bern");

            assertThatThrownBy(() -> service.compare(id(vacancy), GONE_ID)).isInstanceOf(UnknownVacancyException.class);
        }
    }
}
