package io.github.akolpako.jobscrawler.domain.vacancy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import io.github.akolpako.jobscrawler.domain.assertion.VacancyAssert;
import io.github.akolpako.jobscrawler.domain.config.TitleRules;
import io.github.akolpako.jobscrawler.domain.evaluation.Band;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria.HardRule;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria.Mark;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria.Rule;
import io.github.akolpako.jobscrawler.domain.evaluation.CriteriaVersion;
import io.github.akolpako.jobscrawler.domain.evaluation.Evaluation;
import io.github.akolpako.jobscrawler.domain.evaluation.FilterResult;
import io.github.akolpako.jobscrawler.domain.evaluation.FilterResult.Verdict;
import io.github.akolpako.jobscrawler.domain.evaluation.FilterVerdict;
import io.github.akolpako.jobscrawler.domain.evaluation.MinusQuote;
import io.github.akolpako.jobscrawler.domain.evaluation.Rating;
import io.github.akolpako.jobscrawler.domain.evaluation.RatingRejection;
import io.github.akolpako.jobscrawler.domain.evaluation.RatingVerdict;
import io.github.akolpako.jobscrawler.domain.evaluation.RejectReason;
import io.github.akolpako.jobscrawler.domain.evaluation.RuleBreach;
import io.github.akolpako.jobscrawler.domain.evaluation.Score;
import io.github.akolpako.jobscrawler.domain.evaluation.SystemFlag;
import io.github.akolpako.jobscrawler.domain.fixture.CriteriaFixture;
import io.github.akolpako.jobscrawler.domain.fixture.CvCheckFixture;
import io.github.akolpako.jobscrawler.domain.fixture.FilterResultFixture;
import io.github.akolpako.jobscrawler.domain.fixture.Journeys;
import io.github.akolpako.jobscrawler.domain.fixture.PlaceFixture;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyCardFixture;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyFixture;
import io.github.akolpako.jobscrawler.domain.place.CityPlaces;
import io.github.akolpako.jobscrawler.domain.place.CityPlaces.PlacePath;
import io.github.akolpako.jobscrawler.domain.place.Place;
import io.github.akolpako.jobscrawler.domain.shared.Actor;
import io.github.akolpako.jobscrawler.domain.shared.IllegalTransitionException;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

class VacancyTest {

    private static final Instant DISCOVERED_AT = Instant.parse("2026-11-14T08:00:00Z");
    private static final Instant LATER = Instant.parse("2026-11-14T08:05:00Z");
    private static final String NOTE = "/Users/me/vault/CV/applys/Example/Example_Engineer.md";
    private static final FileRef CV = new FileRef(FileRef.Kind.CV, "/Users/me/vault/CV/applys/Example/cv.pdf");
    private static final FileRef LETTER =
            new FileRef(FileRef.Kind.LETTER, "/Users/me/vault/CV/applys/Example/letter.pdf");
    private static final String MOVED_NOTE = "/Users/me/vault/CV/applys/Example AG/Example_Engineer.md";
    private static final FileRef MOVED_CV = new FileRef(FileRef.Kind.CV, "/Users/me/vault/CV/applys/Example AG/cv.pdf");
    private static final TitleRules RULES = VacancyCardFixture.RULES;
    private static final String LOGO = "https://media.jobs.ch/images/logo-1";
    private static final CriteriaVersion CRITERIA = CriteriaFixture.create().firstVersion(LATER);

    private static Vacancy discovered() {
        return Vacancy.discover(VacancyCardFixture.create().build(), RULES, null, DISCOVERED_AT);
    }

    private static Vacancy titleRejected() {
        return Vacancy.discover(
                VacancyCardFixture.create().withRole("Junior Engineer").build(), RULES, null, DISCOVERED_AT);
    }

    @Nested
    class Discover {

        @Test
        void discover_titlePasses_isDiscovered() {
            Vacancy vacancy = Vacancy.discover(VacancyCardFixture.create().build(), RULES, null, DISCOVERED_AT);

            VacancyAssert.assertThat(vacancy).hasStatus(VacancyStatus.DISCOVERED);
        }

        @Test
        void discover_titleFails_isTitleRejected() {
            Vacancy vacancy = Vacancy.discover(
                    VacancyCardFixture.create().withRole("Junior Engineer").build(), RULES, null, DISCOVERED_AT);

            VacancyAssert.assertThat(vacancy).hasStatus(VacancyStatus.TITLE_REJECTED);
        }

        @Test
        void discover_titleFails_recordsFailWord() {
            Vacancy vacancy = Vacancy.discover(
                    VacancyCardFixture.create().withRole("Junior Engineer").build(), RULES, null, DISCOVERED_AT);

            VacancyAssert.assertThat(vacancy).isTitleRejectedFor("junior");
        }

        @Test
        void discover_noPassWord_hasNoTitleMatch() {
            Vacancy vacancy = Vacancy.discover(
                    VacancyCardFixture.create().withRole("Office Manager").build(), RULES, null, DISCOVERED_AT);

            VacancyAssert.assertThat(vacancy).isTitleRejectedFor(null);
        }

        @Test
        void discover_titlePasses_hasNoTitleMatch() {
            Vacancy vacancy = Vacancy.discover(VacancyCardFixture.create().build(), RULES, null, DISCOVERED_AT);

            assertThat(vacancy.titleMatch()).isEmpty();
        }

        @Test
        void discover_card_recordsSourceSeenNow() {
            Vacancy vacancy = Vacancy.discover(VacancyCardFixture.create().build(), RULES, null, DISCOVERED_AT);

            assertThat(vacancy.sources())
                    .containsExactly(new SourceRef(
                            "jobsch",
                            "0b3c8f4e-1d2a-4c5b-9e6f-7a8b9c0d1e2f",
                            "https://www.jobs.ch/en/vacancies/detail/0b3c8f4e-1d2a-4c5b-9e6f-7a8b9c0d1e2f/",
                            LocalDate.of(2026, 11, 13),
                            DISCOVERED_AT));
        }

        @Test
        void discover_cardWithLogo_keepsItWithTheSource() {
            Vacancy vacancy = Vacancy.discover(
                    VacancyCardFixture.create().withLogoUrl(LOGO).build(), RULES, null, DISCOVERED_AT);

            VacancyAssert.assertThat(vacancy).firstSource().hasLogo(LOGO);
        }

        @Test
        void discover_card_startsHistoryFromNothing() {
            Vacancy vacancy = Vacancy.discover(VacancyCardFixture.create().build(), RULES, null, DISCOVERED_AT);

            assertThat(vacancy.history())
                    .containsExactly(new StatusChange(
                            DISCOVERED_AT, null, VacancyStatus.DISCOVERED, Actor.SYSTEM, List.of(), null));
        }

        @Test
        void discover_companyId_isKept() {
            Vacancy vacancy = Vacancy.discover(VacancyCardFixture.create().build(), RULES, "company-7", DISCOVERED_AT);

            assertThat(vacancy.companyId()).isEqualTo("company-7");
        }

        @Test
        void discover_card_hasNoIdAndNoText() {
            Vacancy vacancy = Vacancy.discover(VacancyCardFixture.create().build(), RULES, null, DISCOVERED_AT);

            assertThat(vacancy).extracting(Vacancy::id, Vacancy::text).containsExactly(null, null);
        }
    }

    @Nested
    class AttachText {

        @Test
        void attachText_discovered_isFetchedWithText() {
            Vacancy vacancy = discovered();

            vacancy.attachText("We build payment systems in Java.", Attrs.NONE, LATER);

            VacancyAssert.assertThat(vacancy)
                    .hasStatus(VacancyStatus.FETCHED)
                    .hasText("We build payment systems in Java.");
        }

        @Test
        void attachText_discovered_appendsHistory() {
            Vacancy vacancy = discovered();

            vacancy.attachText("We build payment systems in Java.", Attrs.NONE, LATER);

            VacancyAssert.assertThat(vacancy)
                    .hasLastChange(LATER, VacancyStatus.DISCOVERED, VacancyStatus.FETCHED, Actor.SYSTEM);
        }

        @Test
        void attachText_factsWithText_fillEmptyFacts() {
            Vacancy vacancy = Vacancy.discover(
                    VacancyCardFixture.create()
                            .withAttrs(new Attrs(100000, null, "EUR", "German", null, null))
                            .build(),
                    RULES,
                    null,
                    DISCOVERED_AT);

            vacancy.attachText("Java.", new Attrs(null, null, null, null, "hybrid", "Full-time"), LATER);

            assertThat(vacancy.attrs()).isEqualTo(new Attrs(100000, null, "EUR", "German", "hybrid", "Full-time"));
        }

        @Test
        void attachText_factsWithText_keepFactsOfCard() {
            Vacancy vacancy = Vacancy.discover(
                    VacancyCardFixture.create()
                            .withAttrs(new Attrs(null, null, null, "German", null, "Full-Time"))
                            .build(),
                    RULES,
                    null,
                    DISCOVERED_AT);

            vacancy.attachText("Java.", new Attrs(null, null, null, "English", null, "Part-time"), LATER);

            assertThat(vacancy.attrs()).isEqualTo(new Attrs(null, null, null, "German", null, "Full-Time"));
        }

        @Test
        void attachText_alreadyFetched_throws() {
            Vacancy vacancy = discovered();
            vacancy.attachText("First text.", Attrs.NONE, LATER);

            assertThatThrownBy(() -> vacancy.attachText("Second text.", Attrs.NONE, LATER))
                    .isInstanceOf(IllegalTransitionException.class);
        }

        @Test
        void attachText_titleRejected_throws() {
            Vacancy vacancy = titleRejected();

            assertThatThrownBy(() -> vacancy.attachText("Some text.", Attrs.NONE, LATER))
                    .isInstanceOf(IllegalTransitionException.class);
        }

        @Test
        void attachText_blankText_throws() {
            Vacancy vacancy = discovered();

            assertThatThrownBy(() -> vacancy.attachText(" ", Attrs.NONE, LATER))
                    .isInstanceOf(InvalidValueException.class);
        }
    }

    @Nested
    class ReconsiderTitle {

        private static final TitleRules RELAXED = new TitleRules(List.of("engineer"), List.of(), List.of());

        @Test
        void reconsiderTitle_nowPasses_returnsTrue() {
            Vacancy vacancy = titleRejected();

            boolean changed = vacancy.reconsiderTitle(RELAXED, LATER);

            assertThat(changed).isTrue();
        }

        @Test
        void reconsiderTitle_nowPasses_isDiscoveredWithHistory() {
            Vacancy vacancy = titleRejected();

            vacancy.reconsiderTitle(RELAXED, LATER);

            VacancyAssert.assertThat(vacancy)
                    .hasLastChange(LATER, VacancyStatus.TITLE_REJECTED, VacancyStatus.DISCOVERED, Actor.SYSTEM);
        }

        @Test
        void reconsiderTitle_nowPasses_dropsTitleMatch() {
            Vacancy vacancy = titleRejected();

            vacancy.reconsiderTitle(RELAXED, LATER);

            assertThat(vacancy.titleMatch()).isEmpty();
        }

        @Test
        void reconsiderTitle_otherWordRejects_recordsNewWord() {
            Vacancy vacancy = titleRejected();
            TitleRules renamed = new TitleRules(List.of("engineer"), List.of("junior*"), List.of());

            boolean changed = vacancy.reconsiderTitle(renamed, LATER);

            assertThat(changed).isTrue();
            VacancyAssert.assertThat(vacancy).isTitleRejectedFor("junior*");
            assertThat(vacancy.history()).hasSize(1);
        }

        @Test
        void reconsiderTitle_storedWithoutWord_recordsWord() {
            Vacancy stored = VacancyFixture.create()
                    .withRole("Junior Engineer")
                    .titleRejected("junior")
                    .build();
            Vacancy old = Vacancy.restore(new VacancySnapshot(
                    "v1",
                    null,
                    null,
                    "Junior Engineer",
                    null,
                    stored.sources(),
                    null,
                    stored.attrs(),
                    new VacancyState.TitleRejected(null),
                    Evaluation.NONE,
                    stored.history(),
                    List.of(),
                    null,
                    null,
                    null,
                    null,
                    List.of(),
                    false,
                    0L));

            boolean changed = old.reconsiderTitle(RULES, LATER);

            assertThat(changed).isTrue();
            VacancyAssert.assertThat(old).isTitleRejectedFor("junior");
        }

        @Test
        void titleOutdated_sameWord_isFalse() {
            assertThat(titleRejected().titleOutdated(RULES)).isFalse();
        }

        @Test
        void titleOutdated_nowPasses_isTrue() {
            assertThat(titleRejected().titleOutdated(RELAXED)).isTrue();
        }

        @Test
        void reconsiderTitle_stillFails_staysRejected() {
            Vacancy vacancy = titleRejected();

            boolean changed = vacancy.reconsiderTitle(RULES, LATER);

            assertThat(changed).isFalse();
            VacancyAssert.assertThat(vacancy).hasStatus(VacancyStatus.TITLE_REJECTED);
        }

        @Test
        void reconsiderTitle_notTitleRejected_throws() {
            Vacancy vacancy = discovered();

            assertThatThrownBy(() -> vacancy.reconsiderTitle(RELAXED, LATER))
                    .isInstanceOf(IllegalTransitionException.class);
        }
    }

    @Nested
    class AcceptFilter {

        private static final String TWO_RULES_TEXT = "Fliessend Deutsch (C1) ist Pflicht. 12 months contract.";
        private static final RuleBreach LANGUAGE_RULE = FilterResultFixture.rule("language", "Fliessend Deutsch (C1)");
        private static final RuleBreach LEVEL_RULE = FilterResultFixture.rule("level", "12 months contract");

        private static FilterVerdict reject(String criterion, String quote) {
            return reject(FilterResultFixture.rule(criterion, quote));
        }

        private static FilterVerdict reject(RuleBreach... rules) {
            return new FilterVerdict(Verdict.REJECT, List.of(rules), List.of());
        }

        @Test
        void acceptFilter_pass_isPassedByAgent() {
            Vacancy vacancy = VacancyFixture.create().fetched().build();

            vacancy.acceptFilter(
                    new FilterVerdict(Verdict.PASS, List.of(), List.of()), CRITERIA, CityPlaces.UNRECOGNISED, LATER);

            VacancyAssert.assertThat(vacancy)
                    .hasLastChange(LATER, VacancyStatus.FETCHED, VacancyStatus.PASSED, Actor.AGENT);
        }

        @Test
        void acceptFilter_pass_recordsVerdictAndCriteriaVersion() {
            Vacancy vacancy = VacancyFixture.create().fetched().build();

            vacancy.acceptFilter(
                    new FilterVerdict(
                            Verdict.PASS, List.of(), List.of(Mark.of("office"), Mark.other("Team in Zurich or Bern?"))),
                    CRITERIA,
                    CityPlaces.UNRECOGNISED,
                    LATER);

            assertThat(vacancy.evaluation())
                    .isEqualTo(new Evaluation.Screened(
                            FilterResult.PASSED,
                            List.of(Mark.of("office"), Mark.other("Team in Zurich or Bern?")),
                            List.of(),
                            1,
                            LATER));
        }

        @Test
        void acceptFilter_ruleWithFound_keepsItInTheFilter() {
            Vacancy vacancy =
                    VacancyFixture.create().withText(TWO_RULES_TEXT).fetched().build();

            vacancy.acceptFilter(
                    reject(FilterResultFixture.rule("language", "Fliessend Deutsch (C1)", "German C1")),
                    CRITERIA,
                    CityPlaces.UNRECOGNISED,
                    LATER);

            VacancyAssert.assertThat(vacancy)
                    .evaluation()
                    .hasFilter(FilterResultFixture.rejected(
                            FilterResultFixture.rule("language", "Fliessend Deutsch (C1)", "German C1")));
        }

        @Test
        void acceptFilter_rejectWithQuoteInText_isFiltered() {
            Vacancy vacancy = VacancyFixture.create()
                    .withText("Fliessend Deutsch (C1) ist Pflicht.")
                    .fetched()
                    .build();

            vacancy.acceptFilter(
                    reject("language", "fliessend  deutsch (C1)"), CRITERIA, CityPlaces.UNRECOGNISED, LATER);

            VacancyAssert.assertThat(vacancy)
                    .hasStatus(VacancyStatus.FILTERED)
                    .evaluation()
                    .hasFilter(FilterResultFixture.rejected("language", "fliessend  deutsch (C1)"));
        }

        @Test
        void acceptFilter_rejectWithQuoteInText_recordsRuleInHistory() {
            Vacancy vacancy = VacancyFixture.create()
                    .withText("Fliessend Deutsch (C1) ist Pflicht.")
                    .fetched()
                    .build();

            vacancy.acceptFilter(
                    reject("language", "Fliessend Deutsch (C1)"), CRITERIA, CityPlaces.UNRECOGNISED, LATER);

            VacancyAssert.assertThat(vacancy)
                    .hasLastChange(
                            LATER, VacancyStatus.FETCHED, VacancyStatus.FILTERED, Actor.AGENT, List.of("language"));
        }

        @Test
        void acceptFilter_rejectWithQuoteNotInText_recordsNoRuleInHistory() {
            Vacancy vacancy = VacancyFixture.create().fetched().build();

            vacancy.acceptFilter(reject("language", "German C1 required"), CRITERIA, CityPlaces.UNRECOGNISED, LATER);

            VacancyAssert.assertThat(vacancy)
                    .hasLastChange(LATER, VacancyStatus.FETCHED, VacancyStatus.PASSED, Actor.AGENT);
        }

        @Test
        void acceptFilter_rejectWithQuoteNotInText_passesFlaggedKeepingClaim() {
            Vacancy vacancy = VacancyFixture.create().fetched().build();

            vacancy.acceptFilter(reject("language", "German C1 required"), CRITERIA, CityPlaces.UNRECOGNISED, LATER);

            VacancyAssert.assertThat(vacancy)
                    .hasStatus(VacancyStatus.PASSED)
                    .evaluation()
                    .hasFilter(FilterResultFixture.passedUnconfirmed("language", "German C1 required"))
                    .hasFlags("quote_not_found");
        }

        @Test
        void acceptFilter_rejectQuotingRole_isFiltered() {
            Vacancy vacancy = VacancyFixture.create()
                    .withRole("Java Engineer, 12 months contract")
                    .fetched()
                    .build();

            vacancy.acceptFilter(reject("level", "12 months contract"), CRITERIA, CityPlaces.UNRECOGNISED, LATER);

            VacancyAssert.assertThat(vacancy).hasStatus(VacancyStatus.FILTERED);
        }

        @Test
        void acceptFilter_rejectQuotingCity_isFiltered() {
            Vacancy vacancy = VacancyFixture.create().fetched().build();

            vacancy.acceptFilter(reject("language", "bern"), CRITERIA, CityPlaces.UNRECOGNISED, LATER);

            VacancyAssert.assertThat(vacancy).hasStatus(VacancyStatus.FILTERED);
        }

        @Test
        void acceptFilter_rejectQuotingCompany_isFiltered() {
            Vacancy vacancy = VacancyFixture.create()
                    .withCompany("company-1", "Example Defence AG")
                    .fetched()
                    .build();

            vacancy.acceptFilter(reject("role", "Example Defence"), CRITERIA, CityPlaces.UNRECOGNISED, LATER);

            VacancyAssert.assertThat(vacancy).hasStatus(VacancyStatus.FILTERED);
        }

        @Test
        void acceptFilter_twoRulesQuotedInText_isFilteredByBoth() {
            Vacancy vacancy =
                    VacancyFixture.create().withText(TWO_RULES_TEXT).fetched().build();

            vacancy.acceptFilter(reject(LANGUAGE_RULE, LEVEL_RULE), CRITERIA, CityPlaces.UNRECOGNISED, LATER);

            VacancyAssert.assertThat(vacancy)
                    .hasStatus(VacancyStatus.FILTERED)
                    .evaluation()
                    .hasFilter(FilterResultFixture.rejected(LANGUAGE_RULE, LEVEL_RULE))
                    .hasFlags();
        }

        @Test
        void acceptFilter_twoRulesQuotedInText_recordsBothInHistory() {
            Vacancy vacancy =
                    VacancyFixture.create().withText(TWO_RULES_TEXT).fetched().build();

            vacancy.acceptFilter(reject(LANGUAGE_RULE, LEVEL_RULE), CRITERIA, CityPlaces.UNRECOGNISED, LATER);

            VacancyAssert.assertThat(vacancy)
                    .hasLastChange(
                            LATER,
                            VacancyStatus.FETCHED,
                            VacancyStatus.FILTERED,
                            Actor.AGENT,
                            List.of("language", "level"));
        }

        @Test
        void acceptFilter_oneOfTwoQuotesNotInText_isFilteredKeepingTheOtherUnconfirmed() {
            Vacancy vacancy = VacancyFixture.create()
                    .withText("Fliessend Deutsch (C1) ist Pflicht.")
                    .fetched()
                    .build();

            vacancy.acceptFilter(reject(LANGUAGE_RULE, LEVEL_RULE), CRITERIA, CityPlaces.UNRECOGNISED, LATER);

            VacancyAssert.assertThat(vacancy)
                    .hasStatus(VacancyStatus.FILTERED)
                    .evaluation()
                    .hasFilter(FilterResultFixture.rejected(List.of(LANGUAGE_RULE), List.of(LEVEL_RULE)))
                    .hasFlags();
        }

        @Test
        void acceptFilter_noQuoteOfTwoInText_passesFlaggedKeepingBoth() {
            Vacancy vacancy = VacancyFixture.create().fetched().build();

            vacancy.acceptFilter(reject(LANGUAGE_RULE, LEVEL_RULE), CRITERIA, CityPlaces.UNRECOGNISED, LATER);

            VacancyAssert.assertThat(vacancy)
                    .hasStatus(VacancyStatus.PASSED)
                    .evaluation()
                    .hasFilter(FilterResultFixture.passedUnconfirmed(LANGUAGE_RULE, LEVEL_RULE))
                    .hasFlags("quote_not_found");
        }

        @Test
        void acceptFilter_secondRuleUnknown_throwsAndKeepsVacancyFetched() {
            Vacancy vacancy =
                    VacancyFixture.create().withText(TWO_RULES_TEXT).fetched().build();

            assertThatThrownBy(() -> vacancy.acceptFilter(
                            reject(LANGUAGE_RULE, FilterResultFixture.rule("salary", "12 months contract")),
                            CRITERIA,
                            CityPlaces.UNRECOGNISED,
                            LATER))
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessageStartingWith("Unknown hard rule: salary");
            VacancyAssert.assertThat(vacancy).hasStatus(VacancyStatus.FETCHED);
        }

        @Test
        void acceptFilter_unknownCriterion_throws() {
            Vacancy vacancy = VacancyFixture.create().fetched().build();

            assertThatThrownBy(() ->
                            vacancy.acceptFilter(reject("salary", "German"), CRITERIA, CityPlaces.UNRECOGNISED, LATER))
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessageStartingWith("Unknown hard rule: salary");
        }

        @Test
        void acceptFilter_rejectByRuleThatOnlyMarks_throws() {
            Vacancy vacancy = VacancyFixture.create()
                    .withText("Hybrid, office days by agreement.")
                    .fetched()
                    .build();

            assertThatThrownBy(() ->
                            vacancy.acceptFilter(reject("office", "Hybrid"), CRITERIA, CityPlaces.UNRECOGNISED, LATER))
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessageStartingWith("Unknown hard rule: office");
        }

        @Test
        void acceptFilter_systemFlagAsMark_throws() {
            Vacancy vacancy = VacancyFixture.create().fetched().build();
            FilterVerdict verdict = new FilterVerdict(Verdict.PASS, List.of(), List.of(Mark.of("already_applied")));

            assertThatThrownBy(() -> vacancy.acceptFilter(verdict, CRITERIA, CityPlaces.UNRECOGNISED, LATER))
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessageStartingWith("Unknown marks: [already_applied]");
        }

        @Test
        void acceptFilter_notFetched_throws() {
            Vacancy vacancy = VacancyFixture.create().passed(1).build();
            FilterVerdict verdict = new FilterVerdict(Verdict.PASS, List.of(), List.of());

            assertThatThrownBy(() -> vacancy.acceptFilter(verdict, CRITERIA, CityPlaces.UNRECOGNISED, LATER))
                    .isInstanceOf(IllegalTransitionException.class);
        }
    }

    @Nested
    class Rate {

        private static RatingVerdict verdict(List<Integer> plus, List<Integer> minus, Mark... marks) {
            return new RatingVerdict(plus, minus, List.of(marks), "Lead scope, Java.");
        }

        @Test
        void rate_passed_isNewByAgentWithServerScore() {
            Vacancy vacancy = VacancyFixture.create().passed(1).build();

            vacancy.rate(verdict(List.of(1, 2), List.of()), CRITERIA, Set.of(), LATER);

            VacancyAssert.assertThat(vacancy)
                    .hasStatus(VacancyStatus.NEW)
                    .hasLastChange(LATER, VacancyStatus.PASSED, VacancyStatus.NEW, Actor.AGENT)
                    .evaluation()
                    .hasRating(Rating.scored(List.of(1, 2), List.of(), "Lead scope, Java.", new Score(5, 79)));
        }

        @Test
        void rate_markFromFilterStep_addsNoMinus() {
            Vacancy vacancy = VacancyFixture.create()
                    .passed(1)
                    .withMarks(Mark.of("office"))
                    .build();

            vacancy.rate(verdict(List.of(1), List.of()), CRITERIA, Set.of(), LATER);

            assertThat(vacancy.evaluation().findRating())
                    .get()
                    .extracting(Rating::group, Rating::minus, Rating::score)
                    .containsExactly("yellow", List.of(), new Score(2, 63));
        }

        @Test
        void rate_marksOfBothSteps_areKeptWithoutRepeats() {
            Vacancy vacancy = VacancyFixture.create()
                    .passed(1)
                    .withMarks(Mark.of("office"))
                    .withFlags("quote_not_found")
                    .build();

            vacancy.rate(
                    verdict(List.of(1), List.of(), Mark.of("office"), Mark.of("client")),
                    CRITERIA,
                    Set.of(SystemFlag.REAPPLY_WAIT, SystemFlag.ALREADY_APPLIED),
                    LATER);

            VacancyAssert.assertThat(vacancy)
                    .evaluation()
                    .hasMarks(Mark.of("office"), Mark.of("client"))
                    .hasFlags("quote_not_found", "already_applied", "reapply_wait");
        }

        @Test
        void rate_otherOfRating_replacesOtherOfFilterStep() {
            Vacancy vacancy = VacancyFixture.create()
                    .passed(1)
                    .withMarks(Mark.of("office"), Mark.other("Team location unclear"))
                    .build();

            vacancy.rate(verdict(List.of(1), List.of(), Mark.other("Start date unclear")), CRITERIA, Set.of(), LATER);

            VacancyAssert.assertThat(vacancy)
                    .evaluation()
                    .hasMarks(Mark.of("office"), Mark.other("Start date unclear"));
        }

        @Test
        void rate_withoutOther_keepsOtherOfFilterStep() {
            Vacancy vacancy = VacancyFixture.create()
                    .passed(1)
                    .withMarks(Mark.other("Team location unclear"))
                    .build();

            vacancy.rate(verdict(List.of(1), List.of()), CRITERIA, Set.of(), LATER);

            VacancyAssert.assertThat(vacancy).evaluation().hasMarks(Mark.other("Team location unclear"));
        }

        @Test
        void rate_systemFlagFromAgent_throws() {
            Vacancy vacancy = VacancyFixture.create().passed(1).build();

            assertThatThrownBy(() -> vacancy.rate(
                            verdict(List.of(1), List.of(), Mark.of("reapply_wait")), CRITERIA, Set.of(), LATER))
                    .isInstanceOf(InvalidValueException.class);
        }

        @Test
        void rate_filteredWithOtherCriteriaVersion_throws() {
            Vacancy vacancy = VacancyFixture.create().passed(2).build();

            assertThatThrownBy(() -> vacancy.rate(verdict(List.of(1), List.of()), CRITERIA, Set.of(), LATER))
                    .isInstanceOf(IllegalTransitionException.class)
                    .hasMessageContaining("criteria version 2, not 1");
        }

        @Test
        void rate_minusQuotes_marksOnlyThoseInTheText() {
            Vacancy vacancy = VacancyFixture.create()
                    .withRole("Consultant Java Engineer")
                    .withText("We are a consulting firm. Hybrid, 3 days on site.")
                    .passed(1)
                    .build();
            MinusQuote inText = new MinusQuote(2, "We are a consulting firm.");
            MinusQuote inRoleOnly = new MinusQuote(3, "Consultant Java Engineer");

            vacancy.rate(
                    new RatingVerdict(
                            List.of(1), List.of(2, 3), List.of(), "Consultancy.", List.of(inText, inRoleOnly)),
                    CRITERIA,
                    Set.of(),
                    LATER);

            assertThat(vacancy.evaluation().findRating())
                    .get()
                    .extracting(Rating::minusQuotes, Rating::missedQuotes)
                    .containsExactly(List.of(inText), List.of(inRoleOnly));
        }

        @Test
        void rate_notPassed_throws() {
            Vacancy vacancy = VacancyFixture.create().fetched().build();

            assertThatThrownBy(() -> vacancy.rate(verdict(List.of(1), List.of()), CRITERIA, Set.of(), LATER))
                    .isInstanceOf(IllegalTransitionException.class);
        }
    }

    @Nested
    class Rescore {

        @Test
        void adoptCriteria_rated_scoresWithNewWeightsAndTakesTheVersion() {
            Vacancy vacancy = VacancyFixture.create().passed(1).build();
            vacancy.rate(new RatingVerdict(List.of(1), List.of(), List.of(), "Lead."), CRITERIA, Set.of(), LATER);
            Criteria lighterLead = CriteriaFixture.create()
                    .withPlus(
                            new Rule(1, "Lead, Staff or Principal scope", 0),
                            new Rule(2, "Java, Spring, Kafka", 3),
                            new Rule(3, "Payments, regulated systems, customer data, transport", 1),
                            new Rule(4, "Product company", 1),
                            new Rule(5, "Published range reaches the target", 2))
                    .build();

            vacancy.adoptCriteria(new CriteriaVersion(2, LATER, lighterLead));

            VacancyAssert.assertThat(vacancy)
                    .hasStatus(VacancyStatus.NEW)
                    .evaluation()
                    .hasCriteriaVersion(2)
                    .hasScore(new Score(0, 59));
        }

        @Test
        void adoptCriteria_passed_takesTheVersionWithoutRating() {
            Vacancy vacancy = VacancyFixture.create().passed(1).build();

            vacancy.adoptCriteria(new CriteriaVersion(2, LATER, CRITERIA.criteria()));

            VacancyAssert.assertThat(vacancy).evaluation().hasCriteriaVersion(2).hasNoRating();
        }

        @Test
        void unscored_ratingStoredBeforeScores_isTrueUntilAdopted() {
            Vacancy vacancy = VacancyFixture.create()
                    .ratedAs(new Rating("A", List.of(1, 2), List.of(3), "Lead.", null), 1)
                    .build();
            boolean before = vacancy.unscored();

            vacancy.adoptCriteria(CRITERIA);

            assertThat(vacancy)
                    .extracting(
                            v -> before,
                            Vacancy::unscored,
                            v -> v.evaluation().findRating().orElseThrow().group(),
                            v -> v.evaluation().findRating().orElseThrow().score())
                    .containsExactly(true, false, "yellow", new Score(4, 74));
        }
    }

    @Nested
    class RejectAtRating {

        @Test
        void rejectAtRating_quoteInText_isFilteredByRatingStep() {
            Vacancy vacancy = VacancyFixture.create()
                    .withText("Stack: Python, Django, FastAPI.")
                    .passed(1)
                    .build();

            vacancy.rejectAtRating(
                    new RatingRejection("role", "Stack: Python, Django, FastAPI."),
                    CRITERIA,
                    CityPlaces.UNRECOGNISED,
                    LATER);

            VacancyAssert.assertThat(vacancy)
                    .hasStatus(VacancyStatus.FILTERED)
                    .hasLastChange(LATER, VacancyStatus.PASSED, VacancyStatus.FILTERED, Actor.AGENT, List.of("role"))
                    .evaluation()
                    .hasFilter(FilterResultFixture.rejectedAtRating("role", "Stack: Python, Django, FastAPI."));
        }

        @Test
        void rejectAtRating_withFound_keepsItInTheFilter() {
            Vacancy vacancy = VacancyFixture.create().passed(1).build();

            vacancy.rejectAtRating(
                    new RatingRejection("role", "Bern", "Office in Bern"), CRITERIA, CityPlaces.UNRECOGNISED, LATER);

            VacancyAssert.assertThat(vacancy)
                    .evaluation()
                    .hasFilter(FilterResultFixture.rejectedAtRating(
                            FilterResultFixture.rule("role", "Bern", "Office in Bern")));
        }

        @Test
        void rejectAtRating_quoteInCity_isFiltered() {
            Vacancy vacancy = VacancyFixture.create().passed(1).build();

            vacancy.rejectAtRating(new RatingRejection("role", "Bern"), CRITERIA, CityPlaces.UNRECOGNISED, LATER);

            VacancyAssert.assertThat(vacancy).hasStatus(VacancyStatus.FILTERED);
        }

        @Test
        void rejectAtRating_marksOfFilterStep_areKeptWithCriteriaVersion() {
            Vacancy vacancy = VacancyFixture.create()
                    .passed(1)
                    .withMarks(Mark.of("office"))
                    .withFlags("quote_not_found")
                    .build();

            vacancy.rejectAtRating(
                    new RatingRejection("role", "payment systems in Java"), CRITERIA, CityPlaces.UNRECOGNISED, LATER);

            VacancyAssert.assertThat(vacancy)
                    .evaluation()
                    .hasMarks(Mark.of("office"))
                    .hasFlags("quote_not_found")
                    .hasCriteriaVersion(1);
        }

        @Test
        void rejectAtRating_quoteNotInVacancy_throws() {
            Vacancy vacancy = VacancyFixture.create().passed(1).build();

            assertThatThrownBy(() -> vacancy.rejectAtRating(
                            new RatingRejection("role", "Python only"), CRITERIA, CityPlaces.UNRECOGNISED, LATER))
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessageContaining("not in the text, role, city or company");
        }

        @Test
        void rejectAtRating_unknownCriterion_throws() {
            Vacancy vacancy = VacancyFixture.create().passed(1).build();

            assertThatThrownBy(() -> vacancy.rejectAtRating(
                            new RatingRejection("salary", "Bern"), CRITERIA, CityPlaces.UNRECOGNISED, LATER))
                    .isInstanceOf(InvalidValueException.class);
        }

        @Test
        void rejectAtRating_filteredWithOtherCriteriaVersion_throws() {
            Vacancy vacancy = VacancyFixture.create().passed(2).build();

            assertThatThrownBy(() -> vacancy.rejectAtRating(
                            new RatingRejection("role", "Bern"), CRITERIA, CityPlaces.UNRECOGNISED, LATER))
                    .isInstanceOf(IllegalTransitionException.class);
        }

        @Test
        void rejectAtRating_notPassed_throws() {
            Vacancy vacancy = VacancyFixture.create().fetched().build();

            assertThatThrownBy(() -> vacancy.rejectAtRating(
                            new RatingRejection("role", "Bern"), CRITERIA, CityPlaces.UNRECOGNISED, LATER))
                    .isInstanceOf(IllegalTransitionException.class);
        }

        @Test
        void returnToEvaluation_rejectedAtRating_isFetchedAgain() {
            Vacancy vacancy = VacancyFixture.create().passed(1).build();
            vacancy.rejectAtRating(new RatingRejection("role", "Bern"), CRITERIA, CityPlaces.UNRECOGNISED, LATER);

            vacancy.returnToEvaluation(Actor.USER, LATER);

            assertThat(vacancy)
                    .extracting(Vacancy::status, Vacancy::evaluation)
                    .containsExactly(VacancyStatus.FETCHED, Evaluation.NONE);
        }
    }

    @Nested
    class Blocking {

        static Stream<Vacancy> waiting() {
            return Stream.of(
                    VacancyFixture.create().discovered().build(),
                    VacancyFixture.create().fetched().build(),
                    VacancyFixture.create().passed(1).build());
        }

        @ParameterizedTest
        @MethodSource("waiting")
        void filterOutBlocked_waiting_isFilteredAsCompanyBlocked(Vacancy vacancy) {
            vacancy.filterOutBlocked(LATER);

            VacancyAssert.assertThat(vacancy)
                    .hasStatus(VacancyStatus.FILTERED)
                    .isCompanyBlocked()
                    .evaluation()
                    .hasFilter(FilterResult.COMPANY_BLOCKED);
        }

        @Test
        void filterOutBlocked_fetched_recordsCompanyBlockedInHistory() {
            Vacancy vacancy = VacancyFixture.create().fetched().build();

            vacancy.filterOutBlocked(LATER);

            VacancyAssert.assertThat(vacancy)
                    .hasLastChange(
                            LATER,
                            VacancyStatus.FETCHED,
                            VacancyStatus.FILTERED,
                            Actor.SYSTEM,
                            List.of("company_blocked"));
        }

        @Test
        void filterOutBlocked_passed_dropsFilterVerdict() {
            Vacancy vacancy = VacancyFixture.create()
                    .passed(1)
                    .withMarks(Mark.of("office"))
                    .build();

            vacancy.filterOutBlocked(LATER);

            assertThat(vacancy.evaluation())
                    .extracting(Evaluation::marks, Evaluation::findCriteriaVersion)
                    .containsExactly(List.of(), Optional.empty());
        }

        @Test
        void filterOutBlocked_rated_throws() {
            Vacancy vacancy = VacancyFixture.create().rated(Band.GREEN, 1).build();

            assertThatThrownBy(() -> vacancy.filterOutBlocked(LATER)).isInstanceOf(IllegalTransitionException.class);
        }

        @Test
        void unblock_withoutText_isDiscovered() {
            Vacancy vacancy = VacancyFixture.create().companyBlocked().build();

            vacancy.unblock(LATER);

            assertThat(vacancy)
                    .extracting(Vacancy::status, Vacancy::evaluation)
                    .containsExactly(VacancyStatus.DISCOVERED, Evaluation.NONE);
        }

        @Test
        void unblock_withText_isFetched() {
            Vacancy vacancy =
                    VacancyFixture.create().withText("Java.").companyBlocked().build();

            vacancy.unblock(LATER);

            VacancyAssert.assertThat(vacancy).hasStatus(VacancyStatus.FETCHED);
        }

        @Test
        void unblock_filteredByCriterion_throws() {
            Vacancy vacancy = VacancyFixture.create()
                    .filteredBy("language", "German C1", 1)
                    .build();

            assertThatThrownBy(() -> vacancy.unblock(LATER)).isInstanceOf(IllegalTransitionException.class);
        }
    }

    @Nested
    class JudgeCard {

        @Test
        void discover_newCard_isNotJudged() {
            Vacancy vacancy = discovered();

            VacancyAssert.assertThat(vacancy).hasCardMark(null);
        }

        @Test
        void judgeCard_discovered_keepsStatusAndHistory() {
            Vacancy vacancy = discovered();

            vacancy.judgeCard(CardAdvice.DOWNLOAD, 1, LATER);

            VacancyAssert.assertThat(vacancy)
                    .hasCardMark(new CardMark.Judged(CardAdvice.DOWNLOAD, 1, LATER))
                    .hasLastChange(DISCOVERED_AT, null, VacancyStatus.DISCOVERED, Actor.SYSTEM);
        }

        @Test
        void judgeCard_fetched_throws() {
            Vacancy vacancy = VacancyFixture.create().fetched().build();

            assertThatThrownBy(() -> vacancy.judgeCard(CardAdvice.LATER, 1, LATER))
                    .isInstanceOf(IllegalTransitionException.class);
        }

        @Test
        void judgeCard_returnedByUser_throws() {
            Vacancy vacancy = VacancyFixture.create()
                    .withCardMark(new CardMark.UserReturned(DISCOVERED_AT))
                    .build();

            assertThatThrownBy(() -> vacancy.judgeCard(CardAdvice.LATER, 1, LATER))
                    .isInstanceOf(IllegalStateException.class);
        }

        @Test
        void attachText_judged_dropsMark() {
            Vacancy vacancy = VacancyFixture.create()
                    .withCardMark(new CardMark.Judged(CardAdvice.LATER, 1, DISCOVERED_AT))
                    .build();

            vacancy.attachText("Java and Spring.", Attrs.NONE, LATER);

            VacancyAssert.assertThat(vacancy).hasStatus(VacancyStatus.FETCHED).hasCardMark(null);
        }
    }

    @Nested
    class RejectByCard {

        private static final RuleBreach ON_THE_CARD = new RuleBreach("role", "Software Engineer", "Role");
        private static final RuleBreach OFF_THE_CARD = new RuleBreach("language", "German C1", "Language");

        @Test
        void rejectByCard_quoteOnCard_isFilteredWithoutText() {
            Vacancy vacancy = VacancyFixture.create().build();

            boolean rejected = vacancy.rejectByCard(List.of(ON_THE_CARD), CRITERIA, CityPlaces.UNRECOGNISED, LATER);

            assertThat(rejected).isTrue();
            VacancyAssert.assertThat(vacancy)
                    .isFilteredByCard(ON_THE_CARD)
                    .hasLastChange(
                            LATER, VacancyStatus.DISCOVERED, VacancyStatus.FILTERED, Actor.BUILT_IN, List.of("role"));
        }

        @Test
        void rejectByCard_someQuotesOffCard_keepsThemUnconfirmed() {
            Vacancy vacancy = VacancyFixture.create().build();

            vacancy.rejectByCard(List.of(OFF_THE_CARD, ON_THE_CARD), CRITERIA, CityPlaces.UNRECOGNISED, LATER);

            assertThat(vacancy.evaluation().findFilter())
                    .contains(FilterResult.rejectedByCard(List.of(ON_THE_CARD), List.of(OFF_THE_CARD)));
        }

        @Test
        void rejectByCard_noQuoteOnCard_waitsBehindTheOthers() {
            Vacancy vacancy = VacancyFixture.create().build();

            boolean rejected = vacancy.rejectByCard(List.of(OFF_THE_CARD), CRITERIA, CityPlaces.UNRECOGNISED, LATER);

            assertThat(rejected).isFalse();
            VacancyAssert.assertThat(vacancy)
                    .hasStatus(VacancyStatus.DISCOVERED)
                    .hasCardMark(new CardMark.Judged(CardAdvice.LATER, 1, LATER))
                    .hasLastChange(DISCOVERED_AT, null, VacancyStatus.DISCOVERED, Actor.SYSTEM);
        }

        @Test
        void rejectByCard_unknownRule_throws() {
            Vacancy vacancy = VacancyFixture.create().build();
            List<RuleBreach> rules = List.of(new RuleBreach("unknown", "Software Engineer", "Unknown"));

            assertThatThrownBy(() -> vacancy.rejectByCard(rules, CRITERIA, CityPlaces.UNRECOGNISED, LATER))
                    .isInstanceOf(InvalidValueException.class);
        }

        @Test
        void rejectByCard_returnedByUser_throws() {
            Vacancy vacancy = VacancyFixture.create()
                    .withCardMark(new CardMark.UserReturned(DISCOVERED_AT))
                    .build();

            assertThatThrownBy(
                            () -> vacancy.rejectByCard(List.of(ON_THE_CARD), CRITERIA, CityPlaces.UNRECOGNISED, LATER))
                    .isInstanceOf(IllegalStateException.class);
        }
    }

    @Nested
    class PlaceInAllowedCountry {

        private static final String KONIZ = "Köniz";
        private static final String MUNICH_OFFICE = "office in Munich";
        private static final HardRule COUNTRY_IN_CH =
                new HardRule("country", "Country", "Office outside Switzerland", null, null, List.of("CH"));
        private static final HardRule COUNTRY_WITHOUT_COUNTRIES =
                new HardRule("country", "Country", "Office outside Switzerland", null, null);
        private static final HardRule ROLE = new HardRule("role", "Role", "Pure management, frontend, QA", null, null);
        private static final CriteriaVersion COUNTRY_CRITERIA =
                CriteriaFixture.create().withHardRules(COUNTRY_IN_CH, ROLE).firstVersion(LATER);
        private static final CriteriaVersion FREE_TEXT_CRITERIA = CriteriaFixture.create()
                .withHardRules(COUNTRY_WITHOUT_COUNTRIES, ROLE)
                .firstVersion(LATER);
        private static final Place SWITZERLAND = PlaceFixture.country().build();
        private static final Place GERMANY = PlaceFixture.country()
                .withId("place-de")
                .withCode("DE")
                .withName("Germany")
                .build();
        private static final PlacePath KONIZ_IN_CH = new PlacePath(
                PlaceFixture.city()
                        .withId("place-koniz")
                        .withName(KONIZ)
                        .withParentId(PlaceFixture.SWITZERLAND)
                        .build(),
                List.of(SWITZERLAND));
        private static final PlacePath MUNICH_IN_DE = new PlacePath(
                PlaceFixture.city()
                        .withId("place-munich")
                        .withName("Munich")
                        .withParentId("place-de")
                        .build(),
                List.of(GERMANY));
        private static final PlacePath CITY_OF_A_GONE_PARENT = new PlacePath(
                PlaceFixture.city()
                        .withId("place-somewhere")
                        .withName("Somewhere")
                        .withParentId("place-gone")
                        .build(),
                List.of());
        private static final CityPlaces IN_CH = new CityPlaces.Located(List.of(KONIZ_IN_CH));
        private static final CityPlaces NO_PLACE = new CityPlaces.NoPlace("koniz");
        private static final RuleBreach COUNTRY_BY_CITY = FilterResultFixture.rule("country", KONIZ);
        private static final RuleBreach COUNTRY_BY_TEXT = FilterResultFixture.rule("country", MUNICH_OFFICE);
        private static final RuleBreach ROLE_BY_TEXT = FilterResultFixture.rule("role", "Team lead without code");

        static Stream<CityPlaces> placesNotAllInCountries() {
            return Stream.of(
                    new CityPlaces.Located(List.of(MUNICH_IN_DE)),
                    CityPlaces.UNRECOGNISED,
                    new CityPlaces.Remote("remote"),
                    new CityPlaces.Located(List.of(KONIZ_IN_CH, MUNICH_IN_DE)),
                    new CityPlaces.Located(List.of(CITY_OF_A_GONE_PARENT)));
        }

        private static Vacancy fetchedInKoniz() {
            return VacancyFixture.create()
                    .withCity(KONIZ)
                    .withText("Team lead without code, " + MUNICH_OFFICE + " twice a month.")
                    .fetched()
                    .build();
        }

        private static Vacancy passedInKoniz() {
            return VacancyFixture.create()
                    .withCity(KONIZ)
                    .withText("Team lead without code, " + MUNICH_OFFICE + " twice a month.")
                    .passed(1)
                    .build();
        }

        private static Vacancy cardInKoniz() {
            return VacancyFixture.create()
                    .withCity(KONIZ)
                    .withRole("Team lead without code, " + MUNICH_OFFICE)
                    .build();
        }

        private static FilterVerdict reject(RuleBreach... rules) {
            return new FilterVerdict(Verdict.REJECT, List.of(rules), List.of());
        }

        @Test
        void acceptFilter_cityQuoteAllPlacesInCountries_passesFlagged() {
            Vacancy vacancy = fetchedInKoniz();

            vacancy.acceptFilter(reject(COUNTRY_BY_CITY), COUNTRY_CRITERIA, IN_CH, LATER);

            VacancyAssert.assertThat(vacancy)
                    .hasStatus(VacancyStatus.PASSED)
                    .evaluation()
                    .hasFilter(FilterResultFixture.passedUnconfirmed(COUNTRY_BY_CITY))
                    .hasFlags("place_in_allowed_country");
        }

        @Test
        void acceptFilter_quoteFromText_isFiltered() {
            Vacancy vacancy = fetchedInKoniz();

            vacancy.acceptFilter(reject(COUNTRY_BY_TEXT), COUNTRY_CRITERIA, IN_CH, LATER);

            VacancyAssert.assertThat(vacancy).hasStatus(VacancyStatus.FILTERED);
        }

        @ParameterizedTest
        @MethodSource("placesNotAllInCountries")
        void acceptFilter_cityQuotePlacesNotAllInCountries_isFiltered(CityPlaces places) {
            Vacancy vacancy = fetchedInKoniz();

            vacancy.acceptFilter(reject(COUNTRY_BY_CITY), COUNTRY_CRITERIA, places, LATER);

            VacancyAssert.assertThat(vacancy).hasStatus(VacancyStatus.FILTERED);
        }

        @Test
        void acceptFilter_cityQuoteOfASpellingThatGetsNoPlace_passesFlagged() {
            Vacancy vacancy = fetchedInKoniz();

            vacancy.acceptFilter(reject(COUNTRY_BY_CITY), COUNTRY_CRITERIA, NO_PLACE, LATER);

            VacancyAssert.assertThat(vacancy)
                    .hasStatus(VacancyStatus.PASSED)
                    .evaluation()
                    .hasFlags("quote_not_found");
        }

        @Test
        void acceptFilter_quoteFromTextOfASpellingThatGetsNoPlace_isFiltered() {
            Vacancy vacancy = fetchedInKoniz();

            vacancy.acceptFilter(reject(COUNTRY_BY_TEXT), COUNTRY_CRITERIA, NO_PLACE, LATER);

            VacancyAssert.assertThat(vacancy).hasStatus(VacancyStatus.FILTERED);
        }

        @Test
        void acceptFilter_ruleWithoutCountries_isFiltered() {
            Vacancy vacancy = fetchedInKoniz();

            vacancy.acceptFilter(reject(COUNTRY_BY_CITY), FREE_TEXT_CRITERIA, IN_CH, LATER);

            VacancyAssert.assertThat(vacancy).hasStatus(VacancyStatus.FILTERED);
        }

        @Test
        void acceptFilter_otherRuleConfirmed_isFilteredKeepingCountryUnconfirmed() {
            Vacancy vacancy = fetchedInKoniz();

            vacancy.acceptFilter(reject(COUNTRY_BY_CITY, ROLE_BY_TEXT), COUNTRY_CRITERIA, IN_CH, LATER);

            VacancyAssert.assertThat(vacancy)
                    .hasStatus(VacancyStatus.FILTERED)
                    .evaluation()
                    .hasFilter(FilterResultFixture.rejected(List.of(ROLE_BY_TEXT), List.of(COUNTRY_BY_CITY)))
                    .hasFlags();
        }

        @Test
        void rejectAtRating_cityQuoteAllPlacesInCountries_throws() {
            Vacancy vacancy = passedInKoniz();

            assertThatThrownBy(() -> vacancy.rejectAtRating(
                            new RatingRejection("country", KONIZ), COUNTRY_CRITERIA, IN_CH, LATER))
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessageContaining("rate the vacancy");
        }

        @Test
        void rejectAtRating_quoteFromText_isFiltered() {
            Vacancy vacancy = passedInKoniz();

            vacancy.rejectAtRating(new RatingRejection("country", MUNICH_OFFICE), COUNTRY_CRITERIA, IN_CH, LATER);

            VacancyAssert.assertThat(vacancy).hasStatus(VacancyStatus.FILTERED);
        }

        @ParameterizedTest
        @MethodSource("placesNotAllInCountries")
        void rejectAtRating_cityQuotePlacesNotAllInCountries_isFiltered(CityPlaces places) {
            Vacancy vacancy = passedInKoniz();

            vacancy.rejectAtRating(new RatingRejection("country", KONIZ), COUNTRY_CRITERIA, places, LATER);

            VacancyAssert.assertThat(vacancy).hasStatus(VacancyStatus.FILTERED);
        }

        @Test
        void rejectAtRating_cityQuoteOfASpellingThatGetsNoPlace_throws() {
            Vacancy vacancy = passedInKoniz();

            assertThatThrownBy(() -> vacancy.rejectAtRating(
                            new RatingRejection("country", KONIZ), COUNTRY_CRITERIA, NO_PLACE, LATER))
                    .isInstanceOf(InvalidValueException.class);
        }

        @Test
        void rejectAtRating_ruleWithoutCountries_isFiltered() {
            Vacancy vacancy = passedInKoniz();

            vacancy.rejectAtRating(new RatingRejection("country", KONIZ), FREE_TEXT_CRITERIA, IN_CH, LATER);

            VacancyAssert.assertThat(vacancy).hasStatus(VacancyStatus.FILTERED);
        }

        @Test
        void rejectByCard_cityQuoteAllPlacesInCountries_waitsForText() {
            Vacancy vacancy = cardInKoniz();

            boolean rejected = vacancy.rejectByCard(List.of(COUNTRY_BY_CITY), COUNTRY_CRITERIA, IN_CH, LATER);

            assertThat(rejected).isFalse();
            VacancyAssert.assertThat(vacancy)
                    .hasStatus(VacancyStatus.DISCOVERED)
                    .hasCardMark(new CardMark.Judged(CardAdvice.LATER, 1, LATER));
        }

        @Test
        void rejectByCard_cityQuoteOfASpellingThatGetsNoPlace_waitsForText() {
            Vacancy vacancy = cardInKoniz();

            boolean rejected = vacancy.rejectByCard(List.of(COUNTRY_BY_CITY), COUNTRY_CRITERIA, NO_PLACE, LATER);

            assertThat(rejected).isFalse();
            VacancyAssert.assertThat(vacancy).hasStatus(VacancyStatus.DISCOVERED);
        }

        @Test
        void rejectByCard_quoteFromRole_isFiltered() {
            Vacancy vacancy = cardInKoniz();

            boolean rejected = vacancy.rejectByCard(List.of(COUNTRY_BY_TEXT), COUNTRY_CRITERIA, IN_CH, LATER);

            assertThat(rejected).isTrue();
        }

        @ParameterizedTest
        @MethodSource("placesNotAllInCountries")
        void rejectByCard_cityQuotePlacesNotAllInCountries_isFiltered(CityPlaces places) {
            Vacancy vacancy = cardInKoniz();

            boolean rejected = vacancy.rejectByCard(List.of(COUNTRY_BY_CITY), COUNTRY_CRITERIA, places, LATER);

            assertThat(rejected).isTrue();
        }

        @Test
        void rejectByCard_ruleWithoutCountries_isFiltered() {
            Vacancy vacancy = cardInKoniz();

            boolean rejected = vacancy.rejectByCard(List.of(COUNTRY_BY_CITY), FREE_TEXT_CRITERIA, IN_CH, LATER);

            assertThat(rejected).isTrue();
        }

        @Test
        void rejectByCard_otherRuleConfirmed_isFilteredKeepingCountryUnconfirmed() {
            Vacancy vacancy = cardInKoniz();

            vacancy.rejectByCard(List.of(COUNTRY_BY_CITY, ROLE_BY_TEXT), COUNTRY_CRITERIA, IN_CH, LATER);

            assertThat(vacancy.evaluation().findFilter())
                    .contains(FilterResult.rejectedByCard(List.of(ROLE_BY_TEXT), List.of(COUNTRY_BY_CITY)));
        }
    }

    @Nested
    class ReturnToEvaluation {

        @ParameterizedTest
        @EnumSource(
                value = Actor.class,
                names = {"USER", "AGENT"})
        void returnToEvaluation_filteredByCardOnBehalfOfUser_isNeverJudgedAgain(Actor by) {
            Vacancy vacancy = VacancyFixture.create()
                    .filteredByCard("role", "Software Engineer", 1)
                    .build();

            vacancy.returnToEvaluation(by, LATER);

            VacancyAssert.assertThat(vacancy)
                    .hasStatus(VacancyStatus.DISCOVERED)
                    .hasCardMark(new CardMark.UserReturned(LATER))
                    .hasLastChange(LATER, VacancyStatus.FILTERED, VacancyStatus.DISCOVERED, by);
            assertThat(vacancy.evaluation()).isEqualTo(Evaluation.NONE);
        }

        @Test
        void returnToEvaluation_filteredByCardByServer_isNotJudged() {
            Vacancy vacancy = VacancyFixture.create()
                    .filteredByCard("role", "Software Engineer", 1)
                    .build();

            vacancy.returnToEvaluation(Actor.SYSTEM, LATER);

            VacancyAssert.assertThat(vacancy)
                    .hasStatus(VacancyStatus.DISCOVERED)
                    .hasCardMark(null);
        }

        @Test
        void returnToEvaluation_filtered_isFetchedWithoutEvaluation() {
            Vacancy vacancy = VacancyFixture.create()
                    .filteredBy("language", "German C1", 1)
                    .build();

            vacancy.returnToEvaluation(Actor.USER, LATER);

            assertThat(vacancy)
                    .extracting(
                            Vacancy::status,
                            Vacancy::evaluation,
                            v -> v.history().getLast().by())
                    .containsExactly(VacancyStatus.FETCHED, Evaluation.NONE, Actor.USER);
        }

        @Test
        void returnToEvaluation_rated_isFetched() {
            Vacancy vacancy = VacancyFixture.create().rated(Band.YELLOW, 1).build();

            vacancy.returnToEvaluation(Actor.SYSTEM, LATER);

            VacancyAssert.assertThat(vacancy).hasStatus(VacancyStatus.FETCHED);
        }

        @Test
        void returnToEvaluation_companyBlocked_throws() {
            Vacancy vacancy = VacancyFixture.create().companyBlocked().build();

            assertThatThrownBy(() -> vacancy.returnToEvaluation(Actor.USER, LATER))
                    .isInstanceOf(IllegalTransitionException.class);
        }

        @Test
        void returnToEvaluation_shortlisted_throws() {
            Vacancy vacancy =
                    VacancyFixture.create().decided(VacancyStatus.SHORTLISTED).build();

            assertThatThrownBy(() -> vacancy.returnToEvaluation(Actor.USER, LATER))
                    .isInstanceOf(IllegalTransitionException.class);
        }
    }

    @Nested
    class Decisions {

        @Test
        void shortlist_new_isShortlistedByWhoDecided() {
            Vacancy vacancy = VacancyFixture.create().rated(Band.GREEN, 1).build();

            vacancy.shortlist(Actor.AGENT, LATER);

            VacancyAssert.assertThat(vacancy)
                    .hasLastChange(LATER, VacancyStatus.NEW, VacancyStatus.SHORTLISTED, Actor.AGENT);
        }

        @Test
        void shortlist_passed_throws() {
            Vacancy vacancy = VacancyFixture.create().passed(1).build();

            assertThatThrownBy(() -> vacancy.shortlist(Actor.USER, LATER))
                    .isInstanceOf(IllegalTransitionException.class);
        }

        @ParameterizedTest
        @EnumSource(
                value = VacancyStatus.class,
                names = {"NEW", "SHORTLISTED", "PREPARING", "PREPARED"})
        void reject_awaitingDecision_isRejectedWithReason(VacancyStatus status) {
            Vacancy vacancy = VacancyFixture.create().decided(status).build();

            vacancy.reject(new RejectReason("minus_2", "Consulting"), Actor.USER, LATER);

            VacancyAssert.assertThat(vacancy).isRejectedFor("minus_2", "Consulting");
        }

        @ParameterizedTest
        @EnumSource(
                value = VacancyStatus.class,
                names = {"SHORTLISTED", "REJECTED"})
        void backToReview_decided_isNewWithRatingByWhoDecided(VacancyStatus status) {
            Vacancy vacancy = VacancyFixture.create()
                    .decided(status)
                    .withRejectReason("minus_2", "Consulting")
                    .build();
            Evaluation rated = vacancy.evaluation();

            vacancy.backToReview(Actor.USER, LATER);

            VacancyAssert.assertThat(vacancy)
                    .hasStatus(VacancyStatus.NEW)
                    .hasLastChange(LATER, status, VacancyStatus.NEW, Actor.USER)
                    .evaluation()
                    .isEqualTo(rated);
            assertThat(vacancy.rejection()).isEmpty();
        }

        @Test
        void backToReview_rejectedAfterPreparation_throws() {
            Vacancy vacancy = VacancyFixture.create()
                    .decided(VacancyStatus.REJECTED)
                    .withPreparation(new Preparation(DISCOVERED_AT, NOTE, List.of(CV)))
                    .build();

            assertThatThrownBy(() -> vacancy.backToReview(Actor.USER, LATER))
                    .isInstanceOf(IllegalTransitionException.class)
                    .hasMessageContaining("prepared");
        }

        @ParameterizedTest
        @EnumSource(
                value = VacancyStatus.class,
                names = {"NEW", "PREPARING", "PREPARED", "APPLIED", "CLOSED"})
        void backToReview_notDecidedInReview_throws(VacancyStatus status) {
            Vacancy vacancy = VacancyFixture.create().decided(status).build();

            assertThatThrownBy(() -> vacancy.backToReview(Actor.USER, LATER))
                    .isInstanceOf(IllegalTransitionException.class);
        }

        @ParameterizedTest
        @CsvSource(delimiter = '|', textBlock = """
                EN | Vacancy v1 is New: only a shortlisted one, or one rejected before its application was prepared, goes back
                RU | Вакансия v1 в статусе Новая: вернуть на просмотр можно только вакансию из шорт-листа или отклонённую до подготовки отклика
                DE | Stelle v1 ist Neu: nur eine ausgewählte oder eine vor der Vorbereitung der Bewerbung abgelehnte geht zurück
                """)
        void backToReview_new_namesTheStatusInTheLanguage(MainLanguage language, String expected) {
            Vacancy vacancy = VacancyFixture.create().decided(VacancyStatus.NEW).build();

            assertThatExceptionOfType(IllegalTransitionException.class)
                    .isThrownBy(() -> vacancy.backToReview(Actor.USER, LATER))
                    .satisfies(e -> assertThat(e.message().in(language)).isEqualTo(expected));
        }

        @ParameterizedTest
        @CsvSource(delimiter = '|', textBlock = """
                EN | Vacancy v1 is Fetched, expected New
                RU | Вакансия v1 в статусе Текст скачан, ожидался один из Новая
                DE | Stelle v1 ist Text geladen, erwartet Neu
                """)
        void shortlist_fetched_namesBothStatusesInTheLanguage(MainLanguage language, String expected) {
            Vacancy vacancy = VacancyFixture.create().fetched().build();

            assertThatExceptionOfType(IllegalTransitionException.class)
                    .isThrownBy(() -> vacancy.shortlist(Actor.USER, LATER))
                    .satisfies(e -> assertThat(e.message().in(language)).isEqualTo(expected));
        }

        @ParameterizedTest
        @CsvSource(delimiter = '|', textBlock = """
                EN | Vacancy v1 is Discovered, expected Passed, New, Filtered
                RU | Вакансия v1 в статусе Найдена, ожидался один из Прошла фильтр, Новая, Отсеяна
                DE | Stelle v1 ist Gefunden, erwartet Filter bestanden, Neu, Aussortiert
                """)
        void returnToEvaluation_discovered_listsTheExpectedStatusesInTheLanguage(
                MainLanguage language, String expected) {
            Vacancy vacancy = VacancyFixture.create().discovered().build();

            assertThatExceptionOfType(IllegalTransitionException.class)
                    .isThrownBy(() -> vacancy.returnToEvaluation(Actor.USER, LATER))
                    .satisfies(e -> assertThat(e.message().in(language)).isEqualTo(expected));
        }

        @Test
        void reject_applied_throws() {
            Vacancy vacancy =
                    VacancyFixture.create().decided(VacancyStatus.APPLIED).build();

            assertThatThrownBy(() -> vacancy.reject(RejectReason.other(), Actor.USER, LATER))
                    .isInstanceOf(IllegalTransitionException.class);
        }

        @ParameterizedTest
        @EnumSource(
                value = VacancyStatus.class,
                names = {"PREPARING", "PREPARED"})
        void markApplied_legacyPreparationWithCvCheck_keepsIt(VacancyStatus status) {
            Vacancy vacancy = VacancyFixture.create()
                    .decided(status)
                    .withCvCheck(CvCheckFixture.parsed().build())
                    .build();

            vacancy.markApplied(Actor.USER, LATER);

            VacancyAssert.assertThat(vacancy)
                    .hasStatus(VacancyStatus.APPLIED)
                    .hasCvCheck(CvCheckFixture.parsed().build());
        }

        @ParameterizedTest
        @EnumSource(
                value = VacancyStatus.class,
                names = {"PREPARING", "PREPARED"})
        void reject_legacyPreparationWithCvCheck_keepsIt(VacancyStatus status) {
            Vacancy vacancy = VacancyFixture.create()
                    .decided(status)
                    .withCvCheck(CvCheckFixture.parsed().build())
                    .build();

            vacancy.reject(RejectReason.other(), Actor.USER, LATER);

            VacancyAssert.assertThat(vacancy)
                    .hasStatus(VacancyStatus.REJECTED)
                    .hasCvCheck(CvCheckFixture.parsed().build());
        }

        @ParameterizedTest
        @EnumSource(
                value = VacancyStatus.class,
                names = {"SHORTLISTED", "PREPARING", "PREPARED"})
        void markApplied_readyToApply_isApplied(VacancyStatus status) {
            Vacancy vacancy = VacancyFixture.create().decided(status).build();

            vacancy.markApplied(Actor.USER, LATER);

            VacancyAssert.assertThat(vacancy).hasStatus(VacancyStatus.APPLIED);
        }

        @Test
        void relocatePreparation_appliedWithPreparation_takesPathsKeepingStatusAndHistory() {
            Vacancy vacancy = VacancyFixture.create()
                    .decided(VacancyStatus.APPLIED)
                    .withPreparation(new Preparation(DISCOVERED_AT, NOTE, List.of(CV)))
                    .build();
            int entries = vacancy.history().size();

            vacancy.relocatePreparation(MOVED_NOTE, List.of(MOVED_CV, LETTER));

            VacancyAssert.assertThat(vacancy)
                    .hasStatus(VacancyStatus.APPLIED)
                    .hasPreparation(new Preparation(DISCOVERED_AT, MOVED_NOTE, List.of(MOVED_CV, LETTER)));
            assertThat(vacancy.history()).hasSize(entries);
        }

        @Test
        void relocatePreparation_appliedWithoutPreparation_staysWithout() {
            Vacancy vacancy =
                    VacancyFixture.create().decided(VacancyStatus.APPLIED).build();

            vacancy.relocatePreparation(MOVED_NOTE, List.of(MOVED_CV));

            assertThat(vacancy.preparation()).isEmpty();
        }

        @Test
        void relocatePreparation_cvFileMoved_dropsCvCheck() {
            Vacancy vacancy = VacancyFixture.create()
                    .decided(VacancyStatus.APPLIED)
                    .withCvCheck(CvCheckFixture.parsed().build())
                    .build();

            vacancy.relocatePreparation(null, List.of(MOVED_CV));

            VacancyAssert.assertThat(vacancy).hasCvCheck(null);
        }

        @Test
        void relocatePreparation_cvFileStays_keepsCvCheck() {
            Vacancy vacancy = VacancyFixture.create()
                    .decided(VacancyStatus.APPLIED)
                    .withCvCheck(CvCheckFixture.parsed().build())
                    .build();

            vacancy.relocatePreparation(MOVED_NOTE, List.of());

            VacancyAssert.assertThat(vacancy).hasCvCheck(CvCheckFixture.parsed().build());
        }

        @ParameterizedTest
        @EnumSource(
                value = VacancyStatus.class,
                names = {"SHORTLISTED", "PREPARING", "PREPARED", "CLOSED"})
        void relocatePreparation_notApplied_throws(VacancyStatus status) {
            Vacancy vacancy = VacancyFixture.create()
                    .decided(status)
                    .withPreparation(new Preparation(DISCOVERED_AT, NOTE, List.of(CV)))
                    .build();

            assertThatThrownBy(() -> vacancy.relocatePreparation(MOVED_NOTE, List.of()))
                    .isInstanceOf(IllegalTransitionException.class);
        }

        @Test
        void markApplied_new_throws() {
            Vacancy vacancy = VacancyFixture.create().rated(Band.GREEN, 1).build();

            assertThatThrownBy(() -> vacancy.markApplied(Actor.USER, LATER))
                    .isInstanceOf(IllegalTransitionException.class);
        }

        @ParameterizedTest
        @EnumSource(
                value = VacancyStatus.class,
                names = {"NEW", "SHORTLISTED", "PREPARING", "PREPARED"})
        void close_unfinished_isClosedBySystem(VacancyStatus status) {
            Vacancy vacancy = VacancyFixture.create().decided(status).build();

            vacancy.close(LATER);

            VacancyAssert.assertThat(vacancy)
                    .hasLastChangeClosing(LATER, status, ClosedReason.TAKEN_DOWN, Actor.SYSTEM);
        }

        @Test
        void close_applied_throws() {
            Vacancy vacancy =
                    VacancyFixture.create().decided(VacancyStatus.APPLIED).build();

            assertThatThrownBy(() -> vacancy.close(LATER)).isInstanceOf(IllegalTransitionException.class);
        }

        @Test
        void close_new_isClosedAsTakenDown() {
            Vacancy vacancy = VacancyFixture.create().rated(Band.GREEN, 1).build();

            vacancy.close(LATER);

            VacancyAssert.assertThat(vacancy).isClosedFor(ClosedReason.TAKEN_DOWN);
        }
    }

    @Nested
    class Unseen {

        @Test
        void closeUnseen_discovered_isClosedAsUnseenBySystem() {
            Vacancy vacancy = discovered();

            vacancy.closeUnseen(LATER);

            VacancyAssert.assertThat(vacancy)
                    .isClosedFor(ClosedReason.UNSEEN)
                    .hasLastChangeClosing(LATER, VacancyStatus.DISCOVERED, ClosedReason.UNSEEN, Actor.SYSTEM);
        }

        @Test
        void closeUnseen_fetched_throws() {
            Vacancy vacancy = VacancyFixture.create().fetched().build();

            assertThatThrownBy(() -> vacancy.closeUnseen(LATER)).isInstanceOf(IllegalTransitionException.class);
        }

        @Test
        void closeUnseen_titleRejected_throws() {
            Vacancy vacancy = titleRejected();

            assertThatThrownBy(() -> vacancy.closeUnseen(LATER)).isInstanceOf(IllegalTransitionException.class);
        }

        @Test
        void reopenSeen_closedUnseen_waitsForTextAgain() {
            Vacancy vacancy = VacancyFixture.create().closedUnseen().build();

            vacancy.reopenSeen(LATER);

            VacancyAssert.assertThat(vacancy)
                    .hasLastChange(LATER, VacancyStatus.CLOSED, VacancyStatus.DISCOVERED, Actor.SYSTEM);
            assertThat(vacancy.closedReason()).isEmpty();
        }

        @Test
        void reopenSeen_closedUnseen_leavesBothMovesInTheHistory() {
            Vacancy vacancy = VacancyFixture.create().closedUnseen().build();

            vacancy.reopenSeen(LATER);

            assertThat(vacancy.history())
                    .extracting(StatusChange::from, StatusChange::to, StatusChange::closedReason)
                    .endsWith(
                            tuple(VacancyStatus.DISCOVERED, VacancyStatus.CLOSED, ClosedReason.UNSEEN),
                            tuple(VacancyStatus.CLOSED, VacancyStatus.DISCOVERED, null));
        }

        @Test
        void reopenSeen_closedAsTakenDown_throws() {
            Vacancy vacancy = VacancyFixture.create().closedBeforeText().build();

            assertThatThrownBy(() -> vacancy.reopenSeen(LATER)).isInstanceOf(IllegalStateException.class);
        }

        @Test
        void closedReason_open_isEmpty() {
            assertThat(discovered().closedReason()).isEmpty();
        }
    }

    @Nested
    class Watch {

        @Test
        void watch_new_isWatchedWithItsEvaluation() {
            Vacancy vacancy = VacancyFixture.create().rated(Band.GREEN, 1).build();
            Evaluation rated = vacancy.evaluation();

            vacancy.watch();

            VacancyAssert.assertThat(vacancy)
                    .isWatched()
                    .hasStatus(VacancyStatus.NEW)
                    .evaluation()
                    .isEqualTo(rated);
        }

        @Test
        void watchWithCompany_firstRating_isWatched() {
            Vacancy vacancy = VacancyFixture.create().rated(Band.GREEN, 1).build();

            vacancy.watchWithCompany();

            VacancyAssert.assertThat(vacancy).isWatched().hasStatus(VacancyStatus.NEW);
        }

        @Test
        void watchWithCompany_newBeforeAndUnwatched_staysUnwatched() {
            Vacancy vacancy = new Journeys()
                    .discovered(LATER)
                    .rated(Band.GREEN)
                    .shortlisted()
                    .backToReview()
                    .vacancy();

            vacancy.watchWithCompany();

            VacancyAssert.assertThat(vacancy).isNotWatched();
        }

        @Test
        void watchWithCompany_passed_throws() {
            Vacancy vacancy = VacancyFixture.create().passed(1).build();

            assertThatThrownBy(vacancy::watchWithCompany).isInstanceOf(IllegalStateException.class);
        }

        @Test
        void unwatch_watchedWithCompany_isNotWatched() {
            Vacancy vacancy = VacancyFixture.create()
                    .withCompany("company-1", "Watched AG")
                    .rated(Band.GREEN, 1)
                    .watched()
                    .build();

            vacancy.unwatch();

            VacancyAssert.assertThat(vacancy).isNotWatched().hasStatus(VacancyStatus.NEW);
        }

        @Test
        void unwatch_watched_isNotWatchedWithItsEvaluation() {
            Vacancy vacancy =
                    VacancyFixture.create().rated(Band.GREEN, 1).watched().build();
            Evaluation rated = vacancy.evaluation();

            vacancy.unwatch();

            VacancyAssert.assertThat(vacancy).isNotWatched().evaluation().isEqualTo(rated);
        }

        @ParameterizedTest
        @EnumSource(
                value = VacancyStatus.class,
                names = {"SHORTLISTED", "REJECTED", "APPLIED", "CLOSED"})
        void watch_notNew_throws(VacancyStatus status) {
            Vacancy vacancy = VacancyFixture.create().decided(status).build();

            assertThatThrownBy(vacancy::watch).isInstanceOf(IllegalTransitionException.class);
        }

        @Test
        void unwatch_passed_throws() {
            Vacancy vacancy = VacancyFixture.create().passed(1).watched().build();

            assertThatThrownBy(vacancy::unwatch).isInstanceOf(IllegalTransitionException.class);
        }

        @Test
        void backToReview_watchedBeforeShortlisted_isWatchedAgain() {
            Vacancy vacancy = VacancyFixture.create()
                    .decided(VacancyStatus.SHORTLISTED)
                    .watched()
                    .build();

            vacancy.backToReview(Actor.USER, LATER);

            VacancyAssert.assertThat(vacancy).hasStatus(VacancyStatus.NEW).isWatched();
        }
    }

    @Nested
    class TakePostingDown {

        @Test
        void takePostingDown_onlySource_marksItGoneAndKeepsTheStatus() {
            Vacancy vacancy = VacancyFixture.create().rated(Band.GREEN, 1).build();

            vacancy.takePostingDown("jobsch", LATER);

            VacancyAssert.assertThat(vacancy).hasStatus(VacancyStatus.NEW).hasTakenDownPostings("jobsch:a1");
        }

        @Test
        void takePostingDown_alreadyGone_keepsTheFirstTime() {
            Vacancy vacancy = VacancyFixture.create().rated(Band.GREEN, 1).build();
            vacancy.takePostingDown("jobsch", DISCOVERED_AT);

            vacancy.takePostingDown("jobsch", LATER);

            VacancyAssert.assertThat(vacancy).firstSource().wasTakenDownAt(DISCOVERED_AT);
        }

        @Test
        void takePostingDown_siteWithoutIt_throws() {
            Vacancy vacancy = VacancyFixture.create().rated(Band.GREEN, 1).build();

            assertThatThrownBy(() -> vacancy.takePostingDown("linkedin", LATER))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessage("Vacancy v1 was not found on linkedin");
        }
    }

    @Nested
    class Duplicates {

        private static final DuplicateLink TO_V1 = new DuplicateLink("v1", 0.4, DuplicateLink.Kind.DOUBTFUL);

        @Test
        void linkDuplicate_otherVacancy_linksIt() {
            Vacancy vacancy = VacancyFixture.create().withId("v2").fetched().build();

            vacancy.linkDuplicate(TO_V1);

            VacancyAssert.assertThat(vacancy).isDuplicateOf("v1", DuplicateLink.Kind.DOUBTFUL);
        }

        @Test
        void linkDuplicate_itself_throws() {
            Vacancy vacancy = VacancyFixture.create().fetched().build();

            assertThatThrownBy(() -> vacancy.linkDuplicate(TO_V1)).isInstanceOf(InvalidValueException.class);
        }

        @Test
        void notDuplicate_linked_dropsTheLink() {
            Vacancy vacancy = VacancyFixture.create()
                    .withId("v2")
                    .fetched()
                    .withDuplicateOf(TO_V1)
                    .build();

            vacancy.notDuplicate();

            VacancyAssert.assertThat(vacancy).hasNoDuplicate();
        }

        @Test
        void notDuplicate_notLinked_throws() {
            Vacancy vacancy = VacancyFixture.create().fetched().build();

            assertThatThrownBy(vacancy::notDuplicate).isInstanceOf(IllegalTransitionException.class);
        }

        @Test
        void mergeInto_fetched_isMergedWithAHistoryEntry() {
            Vacancy vacancy = VacancyFixture.create().withId("v2").fetched().build();

            vacancy.mergeInto("v1", Actor.SYSTEM, LATER);

            VacancyAssert.assertThat(vacancy)
                    .isMergedInto("v1")
                    .hasLastChange(LATER, VacancyStatus.FETCHED, VacancyStatus.MERGED, Actor.SYSTEM);
        }

        @Test
        void mergeInto_rated_keepsItsPostingsNotesAndEvaluation() {
            Vacancy vacancy = VacancyFixture.create()
                    .withId("v2")
                    .rated(Band.GREEN, 1)
                    .alsoOn("linkedin", "4000000101")
                    .build();
            vacancy.addDecision("Ask about the team", DISCOVERED_AT);

            vacancy.mergeInto("v1", Actor.USER, LATER);

            VacancyAssert.assertThat(vacancy)
                    .hasPostings("jobsch:a1", "linkedin:4000000101")
                    .evaluation()
                    .hasScore(new Score(2, 85));
            assertThat(vacancy.decisions()).containsExactly(new DecisionNote(DISCOVERED_AT, "Ask about the team"));
        }

        @Test
        void mergeInto_linked_dropsTheLink() {
            Vacancy vacancy = VacancyFixture.create()
                    .withId("v2")
                    .fetched()
                    .withDuplicateOf(TO_V1)
                    .build();

            vacancy.mergeInto("v1", Actor.USER, LATER);

            VacancyAssert.assertThat(vacancy).hasNoDuplicate();
        }

        @Test
        void mergeInto_mergedIntoAnother_movesOver() {
            Vacancy vacancy = VacancyFixture.create().withId("v3").merged("v2").build();

            vacancy.mergeInto("v1", Actor.USER, LATER);

            VacancyAssert.assertThat(vacancy)
                    .isMergedInto("v1")
                    .hasLastChange(LATER, VacancyStatus.MERGED, VacancyStatus.MERGED, Actor.USER);
        }

        @Test
        void mergeInto_samePrimaryAgain_changesNothing() {
            Vacancy vacancy = VacancyFixture.create().withId("v2").merged("v1").build();

            vacancy.mergeInto("v1", Actor.USER, LATER);

            assertThat(vacancy.history()).hasSize(2);
        }

        @ParameterizedTest
        @EnumSource(
                value = VacancyStatus.class,
                names = {"SHORTLISTED", "PREPARING", "PREPARED", "APPLIED"})
        void mergeInto_vacancyTheUserWorksOn_throws(VacancyStatus status) {
            Vacancy vacancy =
                    VacancyFixture.create().withId("v2").decided(status).build();

            assertThatThrownBy(() -> vacancy.mergeInto("v1", Actor.USER, LATER))
                    .isInstanceOf(IllegalTransitionException.class);
        }

        @Test
        void mergeInto_itself_throws() {
            Vacancy vacancy = VacancyFixture.create().fetched().build();

            assertThatThrownBy(() -> vacancy.mergeInto("v1", Actor.USER, LATER))
                    .isInstanceOf(InvalidValueException.class);
        }

        @Test
        void split_merged_goesBackToTheFilterWithoutEvaluation() {
            Vacancy vacancy =
                    VacancyFixture.create().withId("v2").rated(Band.GREEN, 1).build();
            vacancy.mergeInto("v1", Actor.SYSTEM, DISCOVERED_AT);

            vacancy.split(Actor.USER, LATER);

            VacancyAssert.assertThat(vacancy)
                    .hasLastChange(LATER, VacancyStatus.MERGED, VacancyStatus.FETCHED, Actor.USER)
                    .evaluation()
                    .isNotEvaluated();
        }

        @Test
        void split_mergedWithoutText_isDiscovered() {
            Vacancy vacancy = VacancyFixture.create().withId("v2").discovered().build();
            vacancy.mergeInto("v1", Actor.USER, DISCOVERED_AT);

            vacancy.split(Actor.USER, LATER);

            VacancyAssert.assertThat(vacancy).hasStatus(VacancyStatus.DISCOVERED);
        }

        @Test
        void split_notMerged_throws() {
            Vacancy vacancy = VacancyFixture.create().fetched().build();

            assertThatThrownBy(() -> vacancy.split(Actor.USER, LATER)).isInstanceOf(IllegalTransitionException.class);
        }
    }

    @Test
    void postedAt_noSourceDate_isNull() {
        Vacancy vacancy = VacancyFixture.create().withPostedAt(null).build();

        assertThat(vacancy.postedAt()).isNull();
    }

    @Test
    void sources_returnedList_cannotChangeVacancy() {
        Vacancy vacancy = discovered();

        assertThatThrownBy(() -> vacancy.sources().clear()).isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void addDecision_note_isAddedWithoutChangingStatus() {
        Vacancy vacancy = VacancyFixture.create().rated(Band.GREEN, 1).build();

        vacancy.addDecision("Ask about the team", LATER);

        assertThat(vacancy)
                .extracting(
                        Vacancy::decisions,
                        Vacancy::status,
                        noted -> noted.history().size())
                .containsExactly(List.of(new DecisionNote(LATER, "Ask about the team")), VacancyStatus.NEW, 2);
    }

    @Test
    void addDecision_blankNote_throws() {
        Vacancy vacancy = VacancyFixture.create().rated(Band.GREEN, 1).build();

        assertThatThrownBy(() -> vacancy.addDecision(" ", LATER)).isInstanceOf(InvalidValueException.class);
    }

    @Nested
    class Translate {

        private static final String GERMAN = "Wir bauen Zahlungssysteme mit Java und Spring. Deutsch ist ein Plus.";
        private static final String ENGLISH = "We build payment systems with Java and Spring. German is a plus.";

        private static Vacancy rated() {
            return VacancyFixture.create().withText(GERMAN).rated(Band.GREEN, 1).build();
        }

        @Test
        void translate_ratedVacancy_storesTranslation() {
            Vacancy vacancy = rated();

            vacancy.translate("de", "en", ENGLISH, LATER);

            VacancyAssert.assertThat(vacancy).hasTranslation(new Translation("de", MainLanguage.EN, ENGLISH, LATER));
        }

        @Test
        void translate_ratedVacancy_keepsOriginalText() {
            Vacancy vacancy = rated();

            vacancy.translate("de", "en", ENGLISH, LATER);

            VacancyAssert.assertThat(vacancy).hasText(GERMAN);
        }

        @Test
        void translate_languageInCapitals_isStoredAsCode() {
            Vacancy vacancy = rated();

            vacancy.translate(" DE ", "en", ENGLISH, LATER);

            assertThat(vacancy.translation())
                    .extracting(Translation::sourceLanguage)
                    .isEqualTo("de");
        }

        @Test
        void translate_englishWithoutText_storesEnglishMark() {
            Vacancy vacancy = rated();

            vacancy.translate("en", "en", null, LATER);

            VacancyAssert.assertThat(vacancy).hasTranslation(new Translation("en", MainLanguage.EN, null, LATER));
        }

        @Test
        void translate_englishWithText_throws() {
            Vacancy vacancy = rated();

            assertThatThrownBy(() -> vacancy.translate("en", "en", ENGLISH, LATER))
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessageContaining("needs no translation");
        }

        @Test
        void translate_otherLanguageWithoutText_throws() {
            Vacancy vacancy = rated();

            assertThatThrownBy(() -> vacancy.translate("de", "en", " ", LATER))
                    .isInstanceOf(InvalidValueException.class);
        }

        @Test
        void translate_languageName_throws() {
            Vacancy vacancy = rated();

            assertThatThrownBy(() -> vacancy.translate("German", "en", ENGLISH, LATER))
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessageContaining("ISO 639-1");
        }

        @Test
        void translate_intoAnotherMainLanguage_storesItsTarget() {
            Vacancy vacancy = rated();

            vacancy.translate("de", " RU ", ENGLISH, LATER);

            VacancyAssert.assertThat(vacancy).hasTranslation(new Translation("de", MainLanguage.RU, ENGLISH, LATER));
        }

        @Test
        void translate_textAlreadyInTarget_storesMarkWithoutText() {
            Vacancy vacancy = rated();

            vacancy.translate("de", "de", null, LATER);

            VacancyAssert.assertThat(vacancy).hasTranslation(new Translation("de", MainLanguage.DE, null, LATER));
        }

        @Test
        void translate_equalLanguagesWithText_throws() {
            Vacancy vacancy = rated();

            assertThatThrownBy(() -> vacancy.translate("de", "de", ENGLISH, LATER))
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessage("A text in the target language needs no translation: leave the text out");
        }

        @Test
        void translate_differentLanguagesWithoutText_throws() {
            Vacancy vacancy = rated();

            assertThatThrownBy(() -> vacancy.translate("de", "ru", null, LATER))
                    .isInstanceOf(InvalidValueException.class);
        }

        @ParameterizedTest
        @ValueSource(strings = {"fr", "english", ""})
        void translate_targetNotAMainLanguage_throws(String target) {
            Vacancy vacancy = rated();

            assertThatThrownBy(() -> vacancy.translate("de", target, ENGLISH, LATER))
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessageContaining("use one of: en, ru, de");
        }

        @Test
        void translate_summary_throws() {
            Vacancy vacancy = rated();

            assertThatThrownBy(() -> vacancy.translate("de", "en", "Payments, Java.", LATER))
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessageContaining("do not summarise");
        }

        @Test
        void translate_halfTheLength_isAccepted() {
            Vacancy vacancy = rated();
            String half = "x".repeat((int) Math.ceil(GERMAN.length() * Vacancy.MIN_TRANSLATION_SHARE));

            vacancy.translate("de", "en", half, LATER);

            assertThat(vacancy.translation()).isNotNull();
        }

        @Test
        void translate_again_replacesTranslation() {
            Vacancy vacancy = rated();
            vacancy.translate("de", "en", ENGLISH, DISCOVERED_AT);

            vacancy.translate("de", "en", ENGLISH + " Apply now.", LATER);

            VacancyAssert.assertThat(vacancy)
                    .hasTranslation(new Translation("de", MainLanguage.EN, ENGLISH + " Apply now.", LATER));
        }

        @Test
        void translate_changesNeitherStatusNorHistory() {
            Vacancy vacancy = rated();

            vacancy.translate("de", "en", ENGLISH, LATER);

            assertThat(vacancy)
                    .extracting(
                            Vacancy::status, translated -> translated.history().size())
                    .containsExactly(VacancyStatus.NEW, 2);
        }

        @Test
        void translate_passedVacancy_storesTranslation() {
            Vacancy vacancy = VacancyFixture.create().withText(GERMAN).passed(1).build();

            vacancy.translate("de", "en", ENGLISH, LATER);

            assertThat(vacancy.translation()).isNotNull();
        }

        @Test
        void translate_filteredVacancy_throws() {
            Vacancy vacancy = VacancyFixture.create()
                    .withText(GERMAN)
                    .filteredBy("language", "Deutsch", 1)
                    .build();

            assertThatThrownBy(() -> vacancy.translate("de", "en", ENGLISH, LATER))
                    .isInstanceOf(IllegalTransitionException.class);
        }

        @Test
        void translate_fetchedVacancy_throws() {
            Vacancy vacancy = VacancyFixture.create().withText(GERMAN).fetched().build();

            assertThatThrownBy(() -> vacancy.translate("de", "en", ENGLISH, LATER))
                    .isInstanceOf(IllegalTransitionException.class);
        }

        @Test
        void returnToEvaluation_translated_keepsTranslation() {
            Vacancy vacancy = rated();
            vacancy.translate("de", "en", ENGLISH, LATER);

            vacancy.returnToEvaluation(Actor.SYSTEM, LATER);

            assertThat(vacancy.translation()).isNotNull();
        }
    }
}
