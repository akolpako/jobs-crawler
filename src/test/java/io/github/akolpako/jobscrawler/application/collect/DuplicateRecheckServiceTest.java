package io.github.akolpako.jobscrawler.application.collect;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.application.duplicate.DuplicateChecks;
import io.github.akolpako.jobscrawler.application.fake.FakeLimitResets;
import io.github.akolpako.jobscrawler.application.fake.ForwardingDuplicateDecisionRepository;
import io.github.akolpako.jobscrawler.application.fake.SourceRequestsAssert;
import io.github.akolpako.jobscrawler.application.fake.StoredVacancies;
import io.github.akolpako.jobscrawler.application.port.in.collect.CollectionInProgressException;
import io.github.akolpako.jobscrawler.application.port.in.collect.DuplicateRecheck;
import io.github.akolpako.jobscrawler.application.port.out.duplicate.DuplicateDecisionRepository;
import io.github.akolpako.jobscrawler.domain.assertion.VacancyAssert;
import io.github.akolpako.jobscrawler.domain.company.Company;
import io.github.akolpako.jobscrawler.domain.duplicate.DuplicateDecision;
import io.github.akolpako.jobscrawler.domain.duplicate.PairRule;
import io.github.akolpako.jobscrawler.domain.duplicate.PairVerdict;
import io.github.akolpako.jobscrawler.domain.duplicate.UserVerdict;
import io.github.akolpako.jobscrawler.domain.evaluation.Band;
import io.github.akolpako.jobscrawler.domain.fixture.CompanyFixture;
import io.github.akolpako.jobscrawler.domain.fixture.DuplicateDecisionFixture;
import io.github.akolpako.jobscrawler.domain.fixture.PlaceAliasFixture;
import io.github.akolpako.jobscrawler.domain.fixture.RunFixture;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyFixture;
import io.github.akolpako.jobscrawler.domain.vacancy.DuplicateLink;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.net.URISyntaxException;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class DuplicateRecheckServiceTest extends CollectHarness {

    private static final String WEISSENSTEIN_JOBSCH = "6c0000000000000000000001";
    private static final String WEISSENSTEIN_SWISSDEVJOBS = "6c0000000000000000000002";
    private static final String AAREHOF_JOBSCH = "6c0000000000000000000003";
    private static final String AAREHOF_SWISSDEVJOBS = "6c0000000000000000000004";
    private static final Instant SEARCH_STARTED = NOW.minusSeconds(3600);
    private static final String ARCHITECT = "Java Architect";
    private static final String PASS_ID = "recheck-2026-11-14T08:00:00Z";

    private static final JsonNode SAVED = savedVacancies();

    private String companyId = "";

    private static JsonNode savedVacancies() {
        try {
            Path file = Path.of(
                    Objects.requireNonNull(DuplicateRecheckServiceTest.class.getResource("/dedup/sample-pairs.json"))
                            .toURI());
            return JsonMapper.builder().build().readTree(file.toFile()).get("vacancies");
        } catch (URISyntaxException e) {
            throw new IllegalStateException(e);
        }
    }

    @BeforeEach
    void storeCompanyAndPlaces() {
        Company company = companies.insert(
                CompanyFixture.create().unsaved().withName("Example AG").build());
        companyId = Objects.requireNonNull(company.id());
        places.insertAlias(PlaceAliasFixture.create()
                .unsaved()
                .withRaw("Bern")
                .resolved("place-bern")
                .build());
        places.insertAlias(PlaceAliasFixture.create()
                .unsaved()
                .withRaw("Solothurn")
                .resolved("place-solothurn")
                .build());
    }

    private DuplicateRecheckService recheck() {
        return new DuplicateRecheckService(
                collectLock,
                new CollectJournal(runs, new FakeLimitResets(), clock),
                settings,
                new DuplicateChecks(vacancies, places, decisionsInUse),
                new VacancyRecheck(vacancies));
    }

    private static VacancyFixture saved(String id) {
        JsonNode found = SAVED.valueStream()
                .filter(node -> node.get("id").asString().equals(id))
                .findFirst()
                .orElseThrow();
        return VacancyFixture.create()
                .withSource(found.get("site").asString())
                .withRole(found.get("role").asString())
                .withCity(found.get("city").asString())
                .withText(found.get("text").asString());
    }

    private static VacancyFixture retitledElsewhere(String savedId) {
        return saved(savedId).withSource("swissdevjobs").withRole(ARCHITECT);
    }

    private Vacancy store(VacancyFixture fixture) {
        return StoredVacancies.store(vacancies, fixture.withCompany(companyId, "Example AG"));
    }

    private Vacancy inReview(String savedId) {
        return store(saved(savedId).rated(Band.GREEN, 1));
    }

    private Vacancy rejected(String savedId) {
        return store(saved(savedId).decided(VacancyStatus.REJECTED).withRejectReason("minus_1", "Salary"));
    }

    private Vacancy filtered(String savedId) {
        return store(saved(savedId).filteredBy("Level", "Junior", 1));
    }

    private DuplicateDecision theOnlyEntry() {
        assertThat(decisions.all()).hasSize(1);
        return decisions.all().getFirst();
    }

    @Nested
    class SavedPairs {

        @Test
        void recheck_weissensteinInReviewAndRejectedElsewhere_leavesItUnlinked() {
            Vacancy review = inReview(WEISSENSTEIN_JOBSCH);
            rejected(WEISSENSTEIN_SWISSDEVJOBS);

            recheck().recheck();

            VacancyAssert.assertThat(vacancies.get(review))
                    .hasStatus(VacancyStatus.NEW)
                    .hasNoDuplicate();
        }

        @Test
        void recheck_weissensteinInReviewAndRejectedElsewhere_writesTheDecisionWithThePass() {
            Vacancy review = inReview(WEISSENSTEIN_JOBSCH);
            Vacancy other = rejected(WEISSENSTEIN_SWISSDEVJOBS);

            recheck().recheck();

            DuplicateDecision entry = theOnlyEntry();
            assertThat(entry)
                    .extracting(DuplicateDecision::at, DuplicateDecision::vacancyId, DuplicateDecision::otherId)
                    .containsExactly(NOW, review.id(), other.id());
            assertThat((DuplicateDecision.Checked) entry.call())
                    .extracting(
                            DuplicateDecision.Checked::runId,
                            checked -> checked.decision().verdict(),
                            checked -> checked.decision().rule())
                    .containsExactly(PASS_ID, PairVerdict.NONE, PairRule.NONE_BELOW);
        }

        @Test
        void recheck_aarehofInReviewAndOpenElsewhere_mergesItAsACollectionWould() {
            Vacancy other = filtered(AAREHOF_JOBSCH);
            Vacancy review = inReview(AAREHOF_SWISSDEVJOBS);

            recheck().recheck();

            VacancyAssert.assertThat(vacancies.get(review)).isMergedInto(Objects.requireNonNull(other.id()));
        }

        @Test
        void recheck_aarehofWithNeitherInReview_changesNothing() {
            Vacancy jobsch = filtered(AAREHOF_JOBSCH);
            Vacancy swissdev = filtered(AAREHOF_SWISSDEVJOBS);

            DuplicateRecheck done = recheck().recheck();

            assertThat(done.reviewed()).isZero();
            VacancyAssert.assertThat(vacancies.get(jobsch))
                    .hasStatus(VacancyStatus.FILTERED)
                    .hasNoDuplicate();
            VacancyAssert.assertThat(vacancies.get(swissdev))
                    .hasStatus(VacancyStatus.FILTERED)
                    .hasNoDuplicate();
            assertThat(decisions.all()).isEmpty();
        }
    }

    @Test
    void recheck_review_countsEveryVacancyByWhatBecameOfIt() {
        inReview(WEISSENSTEIN_JOBSCH);
        rejected(WEISSENSTEIN_SWISSDEVJOBS);
        StoredVacancies.store(
                vacancies, saved(AAREHOF_JOBSCH).rated(Band.GREEN, 1).withCompany("company-alone", "Alone AG"));
        store(saved(AAREHOF_SWISSDEVJOBS)
                .rated(Band.GREEN, 1)
                .withDuplicateOf(new DuplicateLink("vacancy-9", 0.5, DuplicateLink.Kind.DOUBTFUL)));

        DuplicateRecheck done = recheck().recheck();

        assertThat(done)
                .extracting(
                        DuplicateRecheck::passId,
                        DuplicateRecheck::reviewed,
                        DuplicateRecheck::skipped,
                        DuplicateRecheck::alone,
                        DuplicateRecheck::verdicts,
                        DuplicateRecheck::errors)
                .containsExactly(PASS_ID, 3, 1, 1, Map.of(PairVerdict.NONE, 1), List.of());
    }

    @Test
    void recheck_alreadyLinked_keepsItsLink() {
        DuplicateLink link = new DuplicateLink("vacancy-9", 0.5, DuplicateLink.Kind.PARALLEL);
        Vacancy review = store(saved(WEISSENSTEIN_JOBSCH).rated(Band.GREEN, 1).withDuplicateOf(link));
        rejected(WEISSENSTEIN_SWISSDEVJOBS);

        recheck().recheck();

        VacancyAssert.assertThat(vacancies.get(review)).isDuplicateOf("vacancy-9", DuplicateLink.Kind.PARALLEL);
        assertThat(decisions.all()).isEmpty();
    }

    @Test
    void recheck_bothOfAPairInReview_linksOnlyTheEarlierFound() {
        Vacancy earlier = store(saved(AAREHOF_JOBSCH).rated(Band.GREEN, 1).withDiscoveredAt(SEARCH_STARTED));
        Vacancy later = store(retitledElsewhere(AAREHOF_JOBSCH).rated(Band.GREEN, 1));

        recheck().recheck();

        VacancyAssert.assertThat(vacancies.get(earlier))
                .isDuplicateOf(Objects.requireNonNull(later.id()), DuplicateLink.Kind.DOUBTFUL);
        VacancyAssert.assertThat(vacancies.get(later)).hasNoDuplicate();
    }

    @Test
    void recheck_pairTheUserKeptApart_leavesItAlone() {
        Vacancy review = inReview(WEISSENSTEIN_JOBSCH);
        Vacancy other = rejected(WEISSENSTEIN_SWISSDEVJOBS);
        decisions.insert(DuplicateDecisionFixture.byUser(UserVerdict.NOT_DUPLICATE)
                .withPair(Objects.requireNonNull(review.id()), Objects.requireNonNull(other.id()))
                .build());

        DuplicateRecheck done = recheck().recheck();

        VacancyAssert.assertThat(vacancies.get(review)).hasNoDuplicate();
        assertThat(done.alone()).isOne();
    }

    @Test
    void recheck_pairTheUserSplit_leavesItAlone() {
        Vacancy other = filtered(AAREHOF_JOBSCH);
        Vacancy review = store(retitledElsewhere(AAREHOF_JOBSCH).rated(Band.GREEN, 1));
        decisions.insert(DuplicateDecisionFixture.byUser(UserVerdict.SPLIT)
                .withPair(Objects.requireNonNull(review.id()), Objects.requireNonNull(other.id()))
                .build());

        recheck().recheck();

        VacancyAssert.assertThat(vacancies.get(review)).hasNoDuplicate();
    }

    @Test
    void recheck_groupTheUserKeptApart_leavesItsMergedVacancyOut() {
        Vacancy primary = store(saved(WEISSENSTEIN_SWISSDEVJOBS).filteredBy("Level", "Junior", 1));
        store(retitledElsewhere(AAREHOF_JOBSCH).merged(Objects.requireNonNull(primary.id())));
        Vacancy review = store(saved(AAREHOF_JOBSCH).rated(Band.GREEN, 1));
        decisions.insert(DuplicateDecisionFixture.byUser(UserVerdict.NOT_DUPLICATE)
                .withPair(Objects.requireNonNull(review.id()), Objects.requireNonNull(primary.id()))
                .build());

        recheck().recheck();

        VacancyAssert.assertThat(vacancies.get(review)).hasNoDuplicate();
    }

    @Test
    void recheck_pairTheUserMergedBack_isJudgedAgain() {
        Vacancy other = filtered(AAREHOF_JOBSCH);
        Vacancy review = store(retitledElsewhere(AAREHOF_JOBSCH).rated(Band.GREEN, 1));
        String reviewId = Objects.requireNonNull(review.id());
        String otherId = Objects.requireNonNull(other.id());
        decisions.insert(DuplicateDecisionFixture.byUser(UserVerdict.NOT_DUPLICATE)
                .withPair(reviewId, otherId)
                .build());
        decisions.insert(DuplicateDecisionFixture.byUser(UserVerdict.MERGED)
                .withPair(reviewId, otherId)
                .withAt(NOW.plusSeconds(60))
                .build());

        recheck().recheck();

        VacancyAssert.assertThat(vacancies.get(review)).isDuplicateOf(otherId, DuplicateLink.Kind.DOUBTFUL);
    }

    @Nested
    class OnTheSameSite {

        @Test
        void recheck_otherListedByTheLatestSearch_linksAParallelVacancy() {
            runs.insert(RunFixture.collect()
                    .withSource("jobsch")
                    .startedAt(SEARCH_STARTED)
                    .succeeded()
                    .build());
            Vacancy other = store(saved(AAREHOF_JOBSCH)
                    .filteredBy("Level", "Junior", 1)
                    .withLastSeenAt(SEARCH_STARTED.plusSeconds(60)));
            Vacancy review = store(saved(AAREHOF_JOBSCH).rated(Band.GREEN, 1));

            recheck().recheck();

            VacancyAssert.assertThat(vacancies.get(review))
                    .isDuplicateOf(Objects.requireNonNull(other.id()), DuplicateLink.Kind.PARALLEL);
        }

        @Test
        void recheck_noSearchOfTheSite_linksARepost() {
            Vacancy other = store(saved(AAREHOF_JOBSCH)
                    .filteredBy("Level", "Junior", 1)
                    .withLastSeenAt(SEARCH_STARTED.plusSeconds(60)));
            Vacancy review = store(saved(AAREHOF_JOBSCH).rated(Band.GREEN, 1));

            recheck().recheck();

            VacancyAssert.assertThat(vacancies.get(review))
                    .isDuplicateOf(Objects.requireNonNull(other.id()), DuplicateLink.Kind.REPOSTED);
        }
    }

    @Test
    void recheck_journalDown_keepsTheLinkAndReportsTheError() {
        Vacancy other = filtered(AAREHOF_JOBSCH);
        Vacancy review = store(retitledElsewhere(AAREHOF_JOBSCH).rated(Band.GREEN, 1));
        decisionsInUse = new JournalDown(decisions);

        DuplicateRecheck done = recheck().recheck();

        VacancyAssert.assertThat(vacancies.get(review))
                .isDuplicateOf(Objects.requireNonNull(other.id()), DuplicateLink.Kind.DOUBTFUL);
        assertThat(done.errors())
                .containsExactly("duplicate journal " + review.id() + ": the journal is down (DOUBTFUL kept)");
    }

    @Test
    void recheck_collectionRunning_isRefused() {
        runs.insert(RunFixture.collect().build());
        collectLock.tryAcquire();

        assertThatThrownBy(() -> recheck().recheck()).isInstanceOf(CollectionInProgressException.class);
    }

    @Test
    void recheck_done_givesTheLockBack() {
        recheck().recheck();

        assertThat(collectLock.held()).isFalse();
    }

    @Test
    void recheck_review_sendsNoRequest() {
        inReview(WEISSENSTEIN_JOBSCH);
        rejected(WEISSENSTEIN_SWISSDEVJOBS);

        recheck().recheck();

        SourceRequestsAssert.assertThat(jobsch).hasNoRequests();
        SourceRequestsAssert.assertThat(swissdevjobs).hasNoRequests();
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
}
