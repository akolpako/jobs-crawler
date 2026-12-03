package io.github.akolpako.jobscrawler.domain.vacancy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.domain.assertion.VacancyAssert;
import io.github.akolpako.jobscrawler.domain.evaluation.Band;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyFixture;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class VacancyGroupTest {

    private static final Instant EARLIER = Instant.parse("2026-11-14T08:00:00Z");
    private static final Instant LATER = Instant.parse("2026-11-14T08:05:00Z");

    private static VacancyFixture primary() {
        return VacancyFixture.create().withId("v1").rated(Band.GREEN, 1);
    }

    private static Vacancy mergedOnLinkedin() {
        return VacancyFixture.create()
                .withId("v2")
                .withSource("linkedin")
                .withExternalId("4000000101")
                .merged("v1")
                .build();
    }

    @Test
    void takenDown_primaryWhileAMergedPostingIsListed_staysOpen() {
        Vacancy primary = primary().build();
        VacancyGroup group = new VacancyGroup(primary, List.of(mergedOnLinkedin()));

        List<Vacancy> changed = group.takenDown("v1", "jobsch", LATER);

        assertThat(changed).containsExactly(primary);
        VacancyAssert.assertThat(primary).hasStatus(VacancyStatus.NEW).hasTakenDownPostings("jobsch:a1");
    }

    @Test
    void takenDown_lastPostingOfTheGroup_closesThePrimaryAfterTheMember() {
        Vacancy primary = primary().build();
        primary.takePostingDown("jobsch", EARLIER);
        Vacancy merged = mergedOnLinkedin();
        VacancyGroup group = new VacancyGroup(primary, List.of(merged));

        List<Vacancy> changed = group.takenDown("v2", "linkedin", LATER);

        assertThat(changed).containsExactly(merged, primary);
        VacancyAssert.assertThat(primary).hasStatus(VacancyStatus.CLOSED);
        VacancyAssert.assertThat(merged).isMergedInto("v1").hasTakenDownPostings("linkedin:4000000101");
    }

    @Test
    void takenDown_mergedPostingWhileThePrimaryIsListed_marksOnlyTheMember() {
        Vacancy primary = primary().build();
        Vacancy merged = mergedOnLinkedin();
        VacancyGroup group = new VacancyGroup(primary, List.of(merged));

        List<Vacancy> changed = group.takenDown("v2", "linkedin", LATER);

        assertThat(changed).containsExactly(merged);
        VacancyAssert.assertThat(primary).hasStatus(VacancyStatus.NEW);
    }

    @Test
    void takenDown_primaryOnTwoSitesWithoutMerged_closesWhenBothAreGone() {
        Vacancy primary = primary().alsoOn("linkedin", "4000000101").build();
        primary.takePostingDown("jobsch", EARLIER);
        VacancyGroup group = new VacancyGroup(primary, List.of());

        group.takenDown("v1", "linkedin", LATER);

        VacancyAssert.assertThat(primary)
                .hasStatus(VacancyStatus.CLOSED)
                .hasTakenDownPostings("jobsch:a1", "linkedin:4000000101");
    }

    @Test
    void takenDown_lastPostingOfAnAppliedPrimary_marksItWithoutClosing() {
        Vacancy primary = VacancyFixture.create()
                .withId("v1")
                .decided(VacancyStatus.APPLIED)
                .build();
        VacancyGroup group = new VacancyGroup(primary, List.of());

        group.takenDown("v1", "jobsch", LATER);

        VacancyAssert.assertThat(primary).hasStatus(VacancyStatus.APPLIED).hasTakenDownPostings("jobsch:a1");
    }

    @Test
    void takenDown_vacancyOutsideTheGroup_throws() {
        VacancyGroup group = new VacancyGroup(primary().build(), List.of());

        assertThatThrownBy(() -> group.takenDown("v9", "jobsch", LATER))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Vacancy v9 is not in the group of v1");
    }

    @Test
    void postings_primaryAndMerged_primaryFirst() {
        VacancyGroup group = new VacancyGroup(primary().build(), List.of(mergedOnLinkedin()));

        List<SourceRef> postings = group.postings().toList();

        assertThat(postings).extracting(SourceRef::source).containsExactly("jobsch", "linkedin");
    }

    @Test
    void create_vacancyMergedIntoAnother_throws() {
        Vacancy other = VacancyFixture.create().withId("v3").merged("v9").build();
        Vacancy primary = primary().build();

        assertThatThrownBy(() -> new VacancyGroup(primary, List.of(other)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Vacancy v3 is not merged into v1");
    }

    @Test
    void create_mergedPrimary_throws() {
        Vacancy primary = VacancyFixture.create().withId("v1").merged("v9").build();

        assertThatThrownBy(() -> new VacancyGroup(primary, List.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Vacancy v1 is merged itself, not a primary");
    }
}
