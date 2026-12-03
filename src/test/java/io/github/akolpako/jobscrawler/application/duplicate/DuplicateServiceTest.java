package io.github.akolpako.jobscrawler.application.duplicate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.application.fake.FakeDuplicateDecisionRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeVacancyRepository;
import io.github.akolpako.jobscrawler.application.fake.ForwardingDuplicateDecisionRepository;
import io.github.akolpako.jobscrawler.application.fake.ForwardingVacancyRepository;
import io.github.akolpako.jobscrawler.application.fake.StoredVacancies;
import io.github.akolpako.jobscrawler.application.port.in.vacancy.UnknownVacancyException;
import io.github.akolpako.jobscrawler.application.port.out.duplicate.DuplicateDecisionRepository;
import io.github.akolpako.jobscrawler.domain.assertion.VacancyAssert;
import io.github.akolpako.jobscrawler.domain.duplicate.DuplicateDecision;
import io.github.akolpako.jobscrawler.domain.duplicate.UserVerdict;
import io.github.akolpako.jobscrawler.domain.evaluation.Band;
import io.github.akolpako.jobscrawler.domain.fixture.DuplicateDecisionFixture;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyFixture;
import io.github.akolpako.jobscrawler.domain.shared.Actor;
import io.github.akolpako.jobscrawler.domain.shared.IllegalTransitionException;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import io.github.akolpako.jobscrawler.domain.vacancy.DuplicateLink;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Objects;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class DuplicateServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-20T09:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    private final FakeVacancyRepository vacancies = new FakeVacancyRepository();
    private final FakeDuplicateDecisionRepository decisions = new FakeDuplicateDecisionRepository();
    private final DuplicateService service = new DuplicateService(vacancies, decisions, CLOCK);

    private Vacancy original() {
        return StoredVacancies.store(vacancies, VacancyFixture.create().rated(Band.GREEN, 1));
    }

    private Vacancy linkedTo(Vacancy original, DuplicateLink.Kind kind) {
        return StoredVacancies.store(
                vacancies,
                VacancyFixture.create()
                        .withSource("linkedin")
                        .fetched()
                        .withDuplicateOf(new DuplicateLink(id(original), 0.4, kind)));
    }

    private Vacancy mergedInto(Vacancy primary, String source) {
        return StoredVacancies.store(
                vacancies, VacancyFixture.create().withSource(source).merged(id(primary)));
    }

    private static String id(Vacancy vacancy) {
        return Objects.requireNonNull(vacancy.id());
    }

    @Nested
    class Merge {

        @Test
        void merge_linkedVacancy_isMergedIntoTheOriginalByOneWrite() {
            Vacancy original = original();
            Vacancy duplicate = linkedTo(original, DuplicateLink.Kind.DOUBTFUL);

            service.merge(id(duplicate), null, Actor.USER);

            VacancyAssert.assertThat(vacancies.get(duplicate))
                    .isMergedInto(id(original))
                    .hasPostings("linkedin:" + duplicate.id())
                    .hasNoDuplicate()
                    .hasLastChange(NOW, VacancyStatus.FETCHED, VacancyStatus.MERGED, Actor.USER);
        }

        @Test
        void merge_linkedVacancy_returnsTheOriginalUnchanged() {
            Vacancy original = vacancies.get(original());
            Vacancy duplicate = linkedTo(original, DuplicateLink.Kind.DOUBTFUL);

            Vacancy primary = service.merge(id(duplicate), null, Actor.USER);

            VacancyAssert.assertThat(primary).hasSameStateAs(original);
        }

        @Test
        void merge_into_mergesIntoTheNamedVacancy() {
            Vacancy original = original();
            Vacancy other = StoredVacancies.store(
                    vacancies,
                    VacancyFixture.create().withSource("swissdevjobs").fetched());

            service.merge(id(other), id(original), Actor.AGENT);

            VacancyAssert.assertThat(vacancies.get(other)).isMergedInto(id(original));
        }

        @Test
        void merge_intoAMergedVacancy_goesToItsPrimary() {
            Vacancy original = original();
            Vacancy merged = mergedInto(original, "linkedin");
            Vacancy other = StoredVacancies.store(
                    vacancies,
                    VacancyFixture.create().withSource("swissdevjobs").fetched());

            Vacancy primary = service.merge(id(other), id(merged), Actor.USER);

            assertThat(primary.id()).isEqualTo(original.id());
            VacancyAssert.assertThat(vacancies.get(other)).isMergedInto(id(original));
        }

        @Test
        void merge_primaryWithMergedVacancies_movesThemToTheNewPrimaryFirst() {
            Vacancy original = original();
            Vacancy later = StoredVacancies.store(
                    vacancies,
                    VacancyFixture.create().withSource("swissdevjobs").rated(Band.YELLOW, 1));
            Vacancy merged = mergedInto(later, "linkedin");

            service.merge(id(later), id(original), Actor.USER);

            VacancyAssert.assertThat(vacancies.get(later)).isMergedInto(id(original));
            VacancyAssert.assertThat(vacancies.get(merged)).isMergedInto(id(original));
            assertThat(vacancies.findMergedInto(id(later))).isEmpty();
        }

        @Test
        void merge_primaryIntoItsOwnMergedVacancy_throwsAndChangesNothing() {
            Vacancy original = original();
            Vacancy merged = mergedInto(original, "linkedin");

            assertThatThrownBy(() -> service.merge(id(original), id(merged), Actor.USER))
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessageContaining("which is merged into it");
            VacancyAssert.assertThat(vacancies.get(original)).hasStatus(VacancyStatus.NEW);
        }

        @Test
        void merge_primaryTheUserWorksOn_leavesItsMergedVacancies() {
            Vacancy original = original();
            Vacancy worked = StoredVacancies.store(
                    vacancies,
                    VacancyFixture.create().withSource("swissdevjobs").decided(VacancyStatus.SHORTLISTED));
            Vacancy merged = mergedInto(worked, "linkedin");

            assertThatThrownBy(() -> service.merge(id(worked), id(original), Actor.USER))
                    .isInstanceOf(IllegalTransitionException.class);
            VacancyAssert.assertThat(vacancies.get(merged)).isMergedInto(id(worked));
        }

        @Test
        void merge_notLinkedWithoutInto_throws() {
            Vacancy vacancy = original();

            assertThatThrownBy(() -> service.merge(id(vacancy), null, Actor.USER))
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessageContaining("is linked to no duplicate");
        }

        @ParameterizedTest
        @EnumSource(
                value = VacancyStatus.class,
                names = {"SHORTLISTED", "APPLIED"})
        void merge_vacancyTheUserWorksOn_changesNothing(VacancyStatus status) {
            Vacancy original = original();
            Vacancy worked = StoredVacancies.store(
                    vacancies,
                    VacancyFixture.create()
                            .withSource("linkedin")
                            .decided(status)
                            .withDuplicateOf(new DuplicateLink(id(original), 0.4, DuplicateLink.Kind.DOUBTFUL)));

            assertThatThrownBy(() -> service.merge(id(worked), null, Actor.USER))
                    .isInstanceOf(IllegalTransitionException.class);
            VacancyAssert.assertThat(vacancies.get(worked)).hasStatus(status);
        }

        @Test
        void merge_unknownVacancy_throws() {
            assertThatThrownBy(() -> service.merge("v404", null, Actor.USER))
                    .isInstanceOf(UnknownVacancyException.class);
        }

        @Test
        void merge_duplicateChangedOnceMeanwhile_keepsTheChange() {
            Vacancy original = original();
            Vacancy duplicate = linkedTo(original, DuplicateLink.Kind.DOUBTFUL);
            DuplicateService racing =
                    new DuplicateService(new NoteWrittenBeforeFirstUpdate(vacancies), decisions, CLOCK);

            racing.merge(id(duplicate), null, Actor.USER);

            Vacancy stored = vacancies.get(duplicate);
            VacancyAssert.assertThat(stored).isMergedInto(id(original));
            assertThat(stored.decisions()).extracting(note -> note.text()).containsExactly("Written meanwhile");
        }
    }

    @Nested
    class NotDuplicate {

        @Test
        void notDuplicate_linkedVacancy_dropsTheLink() {
            Vacancy duplicate = linkedTo(original(), DuplicateLink.Kind.DOUBTFUL);

            service.notDuplicate(id(duplicate), Actor.USER);

            VacancyAssert.assertThat(vacancies.get(duplicate)).hasNoDuplicate();
        }

        @Test
        void notDuplicate_linkedVacancy_keepsBoth() {
            Vacancy original = original();
            Vacancy duplicate = linkedTo(original, DuplicateLink.Kind.PARALLEL);

            service.notDuplicate(id(duplicate), Actor.USER);

            VacancyAssert.assertThat(vacancies.get(original)).hasStatus(VacancyStatus.NEW);
            VacancyAssert.assertThat(vacancies.get(duplicate)).hasStatus(VacancyStatus.FETCHED);
        }

        @Test
        void notDuplicate_notLinked_throws() {
            Vacancy vacancy = original();

            assertThatThrownBy(() -> service.notDuplicate(id(vacancy), Actor.USER))
                    .isInstanceOf(IllegalTransitionException.class);
        }
    }

    @Nested
    class Split {

        @Test
        void split_merged_returnsItToTheEvaluation() {
            Vacancy merged = mergedInto(original(), "linkedin");

            service.split(id(merged), Actor.USER);

            VacancyAssert.assertThat(vacancies.get(merged))
                    .hasLastChange(NOW, VacancyStatus.MERGED, VacancyStatus.FETCHED, Actor.USER)
                    .hasNoDuplicate();
        }

        @Test
        void split_notMerged_throws() {
            Vacancy vacancy = original();

            assertThatThrownBy(() -> service.split(id(vacancy), Actor.USER))
                    .isInstanceOf(IllegalTransitionException.class);
        }

        @Test
        void split_unknownVacancy_throws() {
            assertThatThrownBy(() -> service.split("v404", Actor.USER)).isInstanceOf(UnknownVacancyException.class);
        }
    }

    @Nested
    class Journal {

        @Test
        void merge_writesTheCallOnThePairWithThePrimary() {
            Vacancy primary = original();
            Vacancy merged = mergedInto(primary, "jobsch");
            Vacancy duplicate = linkedTo(merged, DuplicateLink.Kind.DOUBTFUL);

            service.merge(id(duplicate), null, Actor.AGENT);

            assertThat(decisions.all())
                    .containsExactly(DuplicateDecisionFixture.byUser(UserVerdict.MERGED)
                            .withAt(NOW)
                            .withPair(id(duplicate), id(primary))
                            .withBy(Actor.AGENT)
                            .build());
        }

        @Test
        void notDuplicate_writesTheCallOnThePairItWasLinkedIn() {
            Vacancy original = original();
            Vacancy duplicate = linkedTo(original, DuplicateLink.Kind.DOUBTFUL);

            service.notDuplicate(id(duplicate), Actor.USER);

            assertThat(decisions.all())
                    .containsExactly(DuplicateDecisionFixture.byUser(UserVerdict.NOT_DUPLICATE)
                            .withAt(NOW)
                            .withPair(id(duplicate), id(original))
                            .build());
        }

        @Test
        void split_writesTheCallOnThePairItWasMergedIn() {
            Vacancy primary = original();
            Vacancy merged = mergedInto(primary, "linkedin");

            service.split(id(merged), Actor.USER);

            assertThat(decisions.all())
                    .containsExactly(DuplicateDecisionFixture.byUser(UserVerdict.SPLIT)
                            .withAt(NOW)
                            .withPair(id(merged), id(primary))
                            .build());
        }

        @Test
        void split_refused_writesNothing() {
            Vacancy vacancy = original();

            assertThatThrownBy(() -> service.split(id(vacancy), Actor.USER))
                    .isInstanceOf(IllegalTransitionException.class);
            assertThat(decisions.all()).isEmpty();
        }

        @Test
        void split_journalFails_keepsTheSplit() {
            Vacancy merged = mergedInto(original(), "linkedin");
            DuplicateService refused = new DuplicateService(vacancies, new JournalDown(decisions), CLOCK);

            refused.split(id(merged), Actor.USER);

            VacancyAssert.assertThat(vacancies.get(merged)).hasStatus(VacancyStatus.FETCHED);
        }
    }

    private static final class JournalDown extends ForwardingDuplicateDecisionRepository {

        JournalDown(DuplicateDecisionRepository delegate) {
            super(delegate);
        }

        @Override
        public void insert(DuplicateDecision decision) {
            throw new IllegalStateException("the journal is down");
        }
    }

    private static final class NoteWrittenBeforeFirstUpdate extends ForwardingVacancyRepository {

        private final FakeVacancyRepository stored;
        private boolean written;

        NoteWrittenBeforeFirstUpdate(FakeVacancyRepository stored) {
            super(stored);
            this.stored = stored;
        }

        @Override
        public Vacancy update(Vacancy vacancy) {
            if (!written) {
                written = true;
                Vacancy current = stored.get(vacancy);
                current.addDecision("Written meanwhile", VacancyFixture.DISCOVERED_AT);
                stored.update(current);
            }
            return super.update(vacancy);
        }
    }
}
