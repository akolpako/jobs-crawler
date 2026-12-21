package io.github.akolpako.jobscrawler.domain.evaluation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.domain.evaluation.Criteria.HardRule;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria.Mark;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria.Rule;
import io.github.akolpako.jobscrawler.domain.fixture.CriteriaFixture;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

class CriteriaTest {

    private static final Criteria CRITERIA = CriteriaFixture.create().build();

    private static RatingVerdict verdict(List<Integer> plus, List<Integer> minus, List<Mark> marks) {
        return new RatingVerdict(plus, minus, marks, "Lead role, Java and Kafka");
    }

    @Nested
    class Scores {

        static Stream<Arguments> presetScores() {
            return Stream.of(
                    Arguments.of(List.of(1, 2, 3, 4, 5), List.of(), 9, 100, Band.GREEN),
                    Arguments.of(List.of(1, 2, 3), List.of(), 6, 84, Band.GREEN),
                    Arguments.of(List.of(1, 2), List.of(), 5, 79, Band.YELLOW),
                    Arguments.of(List.of(), List.of(), 0, 53, Band.YELLOW),
                    Arguments.of(List.of(2), List.of(2), 0, 53, Band.YELLOW),
                    Arguments.of(List.of(1, 2), List.of(2, 3), 1, 58, Band.YELLOW),
                    Arguments.of(List.of(), List.of(1), -2, 42, Band.RED),
                    Arguments.of(List.of(2), List.of(1, 2, 4), -4, 32, Band.RED),
                    Arguments.of(List.of(), List.of(1, 2, 3, 4), -8, 11, Band.RED));
        }

        @ParameterizedTest
        @MethodSource("presetScores")
        void rate_presetWeights_scoresTheSumOfWeightsIntoItsBand(
                List<Integer> plus, List<Integer> minus, int raw, int score, Band band) {
            Rating rating = CRITERIA.rate(verdict(plus, minus, List.of()));

            assertThat(rating)
                    .extracting(Rating::score, Rating::group)
                    .containsExactly(new Score(raw, score), band.key());
        }

        @Test
        void bounds_presetWeights_sumNegativeAndPositiveWeights() {
            assertThat(CRITERIA).extracting(Criteria::lowest, Criteria::highest).containsExactly(-10, 9);
        }

        @Test
        void rescore_otherWeights_keepsPlusesAndMinusesWithNewScore() {
            Rating rated = CRITERIA.rate(verdict(List.of(1), List.of(3), List.of()));
            Criteria heavierCommute = CriteriaFixture.create()
                    .withMinus(
                            new Rule(1, "Published ceiling below the target", -2),
                            new Rule(2, "Consulting or body leasing", -3),
                            new Rule(3, "Commute: 3 office days outside the home city", -5),
                            new Rule(4, "Full-stack with a large frontend share", -2),
                            new Rule(5, "Company red flags in the last 12 months", -2))
                    .build();

            Rating rescored = heavierCommute.rescore(rated);

            assertThat(rescored).isEqualTo(Rating.scored(List.of(1), List.of(3), rated.summary(), new Score(-3, 48)));
        }

        @Test
        void rescore_legacyWatch_keepsRating() {
            Rating watched = new Rating(Rating.LEGACY_WATCH, List.of(), List.of(), "Watch list until 2027-01-31", null);

            assertThat(CRITERIA.rescore(watched)).isEqualTo(watched);
        }

        @Test
        void sameRulesAs_onlyWeightsDiffer_isTrue() {
            Criteria other = CriteriaFixture.create()
                    .withPlus(
                            new Rule(1, "Lead, Staff or Principal scope", 5),
                            new Rule(2, "Java, Spring, Kafka", 0),
                            new Rule(3, "Payments, regulated systems, customer data, transport", 1),
                            new Rule(4, "Product company", 1),
                            new Rule(5, "Published range reaches the target", 2))
                    .build();

            assertThat(CRITERIA.sameRulesAs(other)).isTrue();
        }

        @Test
        void sameRulesAs_ruleTextDiffers_isFalse() {
            Criteria other = CriteriaFixture.create()
                    .withPlus(new Rule(1, "Staff scope", 2))
                    .build();

            assertThat(CRITERIA.sameRulesAs(other)).isFalse();
        }

        @Test
        void sameRulesAs_onlyLabelsDiffer_isTrue() {
            List<HardRule> relabelled = CRITERIA.hardRules().stream()
                    .map(rule ->
                            new HardRule(rule.key(), rule.label() + " check", rule.fail(), rule.unclear(), rule.pass()))
                    .toList();
            Criteria other = CriteriaFixture.create()
                    .withHardRules(relabelled.toArray(HardRule[]::new))
                    .withPlus(
                            new Rule(1, "Lead, Staff or Principal scope", 2, "Scope"),
                            new Rule(2, "Java, Spring, Kafka", 3),
                            new Rule(3, "Payments, regulated systems, customer data, transport", 1),
                            new Rule(4, "Product company", 1),
                            new Rule(5, "Published range reaches the target", 2))
                    .build();

            assertThat(CRITERIA.sameRulesAs(other)).isTrue();
        }

        @Test
        void sameRulesAs_hardRuleUnclearDiffers_isFalse() {
            Criteria other = CriteriaFixture.create()
                    .withHardRules(new HardRule("office", "Office", null, "Office mode not stated", null))
                    .build();

            assertThat(CRITERIA.sameRulesAs(other)).isFalse();
        }

        @Test
        void sameFilterAs_onlyPointRulesDiffer_isTrue() {
            Criteria other = CriteriaFixture.create()
                    .withPlus(new Rule(1, "Staff scope", 2))
                    .build();

            assertThat(CRITERIA.sameFilterAs(other)).isTrue();
        }

        @Test
        void sameFilterAs_notesDiffer_isFalse() {
            Criteria other = CriteriaFixture.create().withNotes("No agencies").build();

            assertThat(CRITERIA.sameFilterAs(other)).isFalse();
        }

        @Test
        void sameFilterAs_hardRuleDiffers_isFalse() {
            Criteria other = CriteriaFixture.create()
                    .withHardRules(new HardRule("office", "Office", null, "Office mode not stated", null))
                    .build();

            assertThat(CRITERIA.sameFilterAs(other)).isFalse();
        }

        @Test
        void name_textWithColon_isTheTextBeforeIt() {
            assertThat(new Rule(3, "Commute: 3 office days", -1).name()).isEqualTo("Commute");
        }

        @Test
        void name_label_isTheLabel() {
            assertThat(new Rule(3, "Commute: 3 office days", -1, "Office days").name())
                    .isEqualTo("Office days");
        }
    }

    @Nested
    class RejectReasons {

        @Test
        void rejectReasons_criteria_rejectingRulesThenMinusesThenOther() {
            assertThat(CRITERIA.rejectReasons())
                    .containsExactly(
                            new RejectReason("role", "Role"),
                            new RejectReason("level", "Level"),
                            new RejectReason("language", "Language"),
                            new RejectReason("minus_1", "Published ceiling below the target"),
                            new RejectReason("minus_2", "Consulting or body leasing"),
                            new RejectReason("minus_3", "Commute"),
                            new RejectReason("minus_4", "Full-stack with a large frontend share"),
                            new RejectReason("minus_5", "Company red flags in the last 12 months"),
                            RejectReason.other());
        }

        @Test
        void rejectReasons_labels_nameTheReasons() {
            Criteria labelled = CriteriaFixture.create()
                    .withHardRules(new HardRule("office_days", "Office", "4 or 5 days", null, "Up to 3 days"))
                    .withMinus(new Rule(1, "Consulting or body leasing", -3, "Consulting"))
                    .build();

            assertThat(labelled.rejectReasons())
                    .containsExactly(
                            new RejectReason("office_days", "Office"),
                            new RejectReason("minus_1", "Consulting"),
                            RejectReason.other());
        }

        @ParameterizedTest
        @ValueSource(strings = {" ", ""})
        void label_blank_isNone(String label) {
            assertThat(new Rule(1, "Text", -1, label).label()).isNull();
        }
    }

    @Nested
    class Marks {

        @Test
        void rate_marks_addNoMinusAndKeepTheScore() {
            RatingVerdict verdict = verdict(
                    List.of(1),
                    List.of(),
                    List.of(Mark.of("office"), Mark.of("language"), Mark.other("Hybrid days unclear")));

            Rating rating = CRITERIA.rate(verdict);

            assertThat(rating).extracting(Rating::minus, Rating::score).containsExactly(List.of(), new Score(2, 63));
        }

        @Test
        void rate_markOfRuleThatOnlyRejects_throws() {
            RatingVerdict verdict = verdict(List.of(1), List.of(), List.of(Mark.of("office"), Mark.of("level")));

            assertThatThrownBy(() -> CRITERIA.rate(verdict))
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessageStartingWith("Unknown marks: [level]");
        }

        @Test
        void rate_unknownMark_throws() {
            RatingVerdict verdict = verdict(List.of(1), List.of(), List.of(Mark.of("remote_only")));

            assertThatThrownBy(() -> CRITERIA.rate(verdict))
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessageStartingWith("Unknown marks: [remote_only]");
        }

        @Test
        void other_thirtyCharacters_isKept() {
            String text = "x".repeat(Criteria.OTHER_MAX_LENGTH);

            assertThat(Mark.other(text).text()).isEqualTo(text);
        }

        @Test
        void other_longerThanThirty_throws() {
            String text = "x".repeat(Criteria.OTHER_MAX_LENGTH + 1);

            assertThatThrownBy(() -> Mark.other(text))
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessageStartingWith("The text of the mark 'other' has 31 characters, at most 30");
        }

        @Test
        void mark_storedOtherUnderTheEarlierLimit_keepsItsText() {
            String text = "x".repeat(60);

            assertThat(new Mark(Criteria.OTHER, text).text()).isEqualTo(text);
        }

        @ParameterizedTest
        @ValueSource(strings = {"", "  "})
        void other_withoutText_throws(String text) {
            assertThatThrownBy(() -> Mark.other(text))
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessageStartingWith("The mark 'other' needs a text");
        }

        @Test
        void markOfRule_withText_throws() {
            assertThatThrownBy(() -> new Mark("office", "Three days?"))
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessage("Only the mark 'other' has a text, not 'office'");
        }

        @Test
        void requireRejecting_ruleThatOnlyMarks_throws() {
            assertThatThrownBy(() -> CRITERIA.requireRejecting("office"))
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessageStartingWith("Unknown hard rule: office");
        }
    }

    @Nested
    class Countries {

        private static HardRule countryRule(String fail, List<String> countries) {
            return new HardRule("country", "Country", fail, null, null, countries);
        }

        @Test
        void hardRule_lowerCaseCodesWithSpacesAndRepeats_keepsThemUpperCaseOnce() {
            HardRule rule = countryRule("Office outside Switzerland", List.of(" ch", "LI", "CH"));

            assertThat(rule.countries()).containsExactly("CH", "LI");
        }

        @ParameterizedTest
        @ValueSource(strings = {"Switzerland", "CHE", "XX", ""})
        void hardRule_notAnIsoCode_throws(String code) {
            assertThatThrownBy(() -> countryRule("Office outside Switzerland", List.of(code)))
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessageStartingWith("Hard rule 'Country' names a country by its ISO 3166 code");
        }

        @Test
        void hardRule_countriesWithoutFail_throws() {
            assertThatThrownBy(
                            () -> new HardRule("country", "Country", null, "Country not stated", null, List.of("CH")))
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessage("Hard rule 'Country' names countries only with 'fail'");
        }

        @Test
        void hardRule_withoutCountries_hasNone() {
            HardRule rule = new HardRule("country", "Country", "Office outside Switzerland", null, null);

            assertThat(rule.countries()).isEmpty();
        }

        static Stream<Arguments> placeCountries() {
            return Stream.of(
                    Arguments.of(Set.of("CH"), true),
                    Arguments.of(Set.of("CH", "LI"), true),
                    Arguments.of(Set.of("CH", "DE"), false),
                    Arguments.of(Set.of(), false));
        }

        @ParameterizedTest
        @MethodSource("placeCountries")
        void allowsAll_placeCountries_onlyWhenAllAreListed(Set<String> places, boolean allowed) {
            HardRule rule = countryRule("Office outside Switzerland", List.of("CH", "LI"));

            assertThat(rule.allowsAll(places)).isEqualTo(allowed);
        }

        @Test
        void allowsAll_ruleWithoutCountries_isFalse() {
            HardRule rule = new HardRule("country", "Country", "Office outside Switzerland", null, null);

            assertThat(rule.allowsAll(Set.of("CH"))).isFalse();
        }
    }

    @Nested
    class Keys {

        @ParameterizedTest
        @CsvSource({
            "Language, language",
            "Office days, office_days",
            "'  Role / level!  ', role_level",
            "Développeur, developpeur",
            "Язык, rule"
        })
        void keyFor_label_lowerCaseWordsJoinedByUnderscore(String label, String key) {
            assertThat(HardRule.keyFor(label, Set.of())).isEqualTo(key);
        }

        @Test
        void keyFor_keyTaken_addsNumber() {
            assertThat(HardRule.keyFor("Language", Set.of("language", "language_2")))
                    .isEqualTo("language_3");
        }

        @ParameterizedTest
        @CsvSource({
            "Other, other_2",
            "Company blocked, company_blocked_2",
            "Minus 1, minus_1_2",
            "Already applied, already_applied_2"
        })
        void keyFor_reservedKey_addsNumber(String label, String key) {
            assertThat(HardRule.keyFor(label, Set.of())).isEqualTo(key);
        }
    }

    @Nested
    class Result {

        @Test
        void rate_unsortedRepeatedNumbers_storesThemSortedOnce() {
            Rating rating = CRITERIA.rate(verdict(List.of(4, 1, 4, 2), List.of(3, 2, 3), List.of()));

            assertThat(rating)
                    .isEqualTo(Rating.scored(
                            List.of(1, 2, 4), List.of(2, 3), "Lead role, Java and Kafka", new Score(2, 63)));
        }

        @Test
        void rate_unknownPlus_throws() {
            RatingVerdict verdict = verdict(List.of(1, 9), List.of(), List.of());

            assertThatThrownBy(() -> CRITERIA.rate(verdict))
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessage("Unknown plus numbers: [9]");
        }

        @Test
        void rate_unknownMinus_throws() {
            RatingVerdict verdict = verdict(List.of(1), List.of(7), List.of());

            assertThatThrownBy(() -> CRITERIA.rate(verdict))
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessage("Unknown minus numbers: [7]");
        }
    }

    @Nested
    class MinusQuotes {

        private static final String TEXT = "We are a consulting firm.\nYou work at the client site 3 days a week.";

        private static RatingVerdict quoted(List<Integer> minus, MinusQuote... quotes) {
            return new RatingVerdict(List.of(1), minus, List.of(), "Lead role at a consultancy", List.of(quotes));
        }

        @Test
        void rate_quoteInText_keepsItToMark() {
            MinusQuote consulting = new MinusQuote(2, "We are a consulting firm.");

            Rating rating = CRITERIA.rate(quoted(List.of(2), consulting), TEXT);

            assertThat(rating)
                    .extracting(Rating::minusQuotes, Rating::missedQuotes)
                    .containsExactly(List.of(consulting), List.of());
        }

        @Test
        void rate_quoteWithOtherCaseAndSpaces_isFound() {
            MinusQuote commute = new MinusQuote(3, "you work at the CLIENT site  3 days a week");

            Rating rating = CRITERIA.rate(quoted(List.of(3), commute), TEXT);

            assertThat(rating.minusQuotes()).containsExactly(commute);
        }

        @Test
        void rate_quoteNotInText_keepsItApartAndStoresTheRating() {
            MinusQuote invented = new MinusQuote(2, "Body leasing for banks.");

            Rating rating = CRITERIA.rate(quoted(List.of(2), invented), TEXT);

            assertThat(rating)
                    .extracting(Rating::minus, Rating::minusQuotes, Rating::missedQuotes)
                    .containsExactly(List.of(2), List.of(), List.of(invented));
        }

        @Test
        void rate_noText_missesEveryQuote() {
            MinusQuote consulting = new MinusQuote(2, "We are a consulting firm.");

            Rating rating = CRITERIA.rate(quoted(List.of(2), consulting), null);

            assertThat(rating.missedQuotes()).containsExactly(consulting);
        }

        @Test
        void rate_quoteOfRedFlagMinus_isKeptLikeAnyOther() {
            MinusQuote redFlag = new MinusQuote(5, "consulting firm");

            Rating rating = CRITERIA.rate(quoted(List.of(5), redFlag), TEXT);

            assertThat(rating.minusQuotes()).containsExactly(redFlag);
        }

        @Test
        void rate_quotesInOtherOrder_sortsThemByMinus() {
            RatingVerdict verdict =
                    quoted(List.of(2, 3), new MinusQuote(3, "client site"), new MinusQuote(2, "consulting firm"));

            Rating rating = CRITERIA.rate(verdict, TEXT);

            assertThat(rating.minusQuotes()).extracting(MinusQuote::n).containsExactly(2, 3);
        }

        @Test
        void rate_quoteOfUnmarkedMinus_throws() {
            RatingVerdict verdict = quoted(List.of(2), new MinusQuote(3, "client site"));

            assertThatThrownBy(() -> CRITERIA.rate(verdict, TEXT))
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessageStartingWith("A quote of minus 3, which the rating does not mark");
        }

        @Test
        void rate_minusQuotedTwice_throws() {
            RatingVerdict verdict =
                    quoted(List.of(2), new MinusQuote(2, "consulting firm"), new MinusQuote(2, "We are"));

            assertThatThrownBy(() -> CRITERIA.rate(verdict, TEXT))
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessage("Minus 2 is quoted twice: give one quote per minus");
        }

        @Test
        void rescore_otherWeights_keepsQuotes() {
            Rating rated = CRITERIA.rate(
                    quoted(List.of(2, 3), new MinusQuote(2, "consulting firm"), new MinusQuote(3, "Not there")), TEXT);

            Rating rescored = CRITERIA.rescore(rated);

            assertThat(rescored)
                    .extracting(Rating::minusQuotes, Rating::missedQuotes)
                    .containsExactly(rated.minusQuotes(), rated.missedQuotes());
        }
    }

    @Nested
    class Findings {

        private static final Finding STAFF_SCOPE = new Finding(1, "Staff scope");
        private static final Finding JAVA_STACK = new Finding(2, "Java, Spring, Kafka");
        private static final Finding CLIENT_PLACEMENTS = new Finding(2, "Client placements");

        private static RatingVerdict found(List<Finding> plusFound, List<Finding> minusFound) {
            return new RatingVerdict(
                    List.of(1, 2),
                    List.of(2),
                    List.of(),
                    "Staff role at a consultancy",
                    List.of(),
                    plusFound,
                    minusFound);
        }

        @Test
        void rate_noFindings_storesTheRatingWithout() {
            Rating rating = CRITERIA.rate(found(List.of(), List.of()));

            assertThat(rating).extracting(Rating::plusFound, Rating::minusFound).containsExactly(List.of(), List.of());
        }

        @Test
        void rate_findingsInOtherOrder_storesThemByNumber() {
            Rating rating = CRITERIA.rate(found(List.of(JAVA_STACK, STAFF_SCOPE), List.of(CLIENT_PLACEMENTS)));

            assertThat(rating)
                    .extracting(Rating::plusFound, Rating::minusFound)
                    .containsExactly(List.of(STAFF_SCOPE, JAVA_STACK), List.of(CLIENT_PLACEMENTS));
        }

        @Test
        void rate_findingOfUnmarkedPlus_throws() {
            RatingVerdict verdict = found(List.of(new Finding(4, "Own product")), List.of());

            assertThatThrownBy(() -> CRITERIA.rate(verdict))
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessage("A finding of plus 4, which the rating does not mark: give findings only for the "
                            + "pluses in plus");
        }

        @Test
        void rate_findingOfUnmarkedMinus_throws() {
            RatingVerdict verdict = found(List.of(), List.of(new Finding(3, "Three office days")));

            assertThatThrownBy(() -> CRITERIA.rate(verdict))
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessage("A finding of minus 3, which the rating does not mark: give findings only for the "
                            + "minuses in minus");
        }

        @Test
        void rate_plusFoundTwice_throws() {
            RatingVerdict verdict = found(List.of(STAFF_SCOPE, new Finding(1, "Lead role")), List.of());

            assertThatThrownBy(() -> CRITERIA.rate(verdict))
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessage("Plus 1 has two findings: give one per plus");
        }

        @Test
        void rate_minusFoundTwice_throws() {
            RatingVerdict verdict = found(List.of(), List.of(CLIENT_PLACEMENTS, new Finding(2, "Body leasing")));

            assertThatThrownBy(() -> CRITERIA.rate(verdict))
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessage("Minus 2 has two findings: give one per minus");
        }

        @ParameterizedTest
        @CsvSource(
                delimiter = '|',
                value = {
                    "Owner of the payment settlement and clearing infrastructure in Bern | 10 | 67",
                    "Zahlungsverkehrsabwicklungsinfrastruktur-Gesamtverantwortlichkeit | 1 | 65"
                })
        void rate_findingOverTheLimits_throws(String words, int wordCount, int length) {
            RatingVerdict verdict = found(List.of(new Finding(1, words)), List.of());

            assertThatThrownBy(() -> CRITERIA.rate(verdict))
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessage("The finding \"" + words + "\" is too long: words: " + wordCount + ", characters: "
                            + length + "; allowed are words: 3, characters: 30");
        }

        @ParameterizedTest
        @ValueSource(
                strings = {
                    "Java, Spring, Kafka",
                    "Senior with real ownership",
                    "Payment settlement and clearing infrastructure"
                })
        void rate_findingWithinTheLimits_isKept(String words) {
            Finding within = new Finding(1, words);

            Rating rating = CRITERIA.rate(found(List.of(within), List.of()));

            assertThat(rating.plusFound()).containsExactly(within);
        }

        @Test
        void rate_blankFinding_throws() {
            assertThatThrownBy(() -> CRITERIA.rate(found(List.of(new Finding(1, "  ")), List.of())))
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessage("The finding of number 1 is blank: name what the text shows in a few words");
        }

        @Test
        void rescore_minusNoLongerKept_dropsItsFinding() {
            Rating rated = CRITERIA.rate(found(List.of(STAFF_SCOPE), List.of(CLIENT_PLACEMENTS)));

            Rating rescored = rated.withScore(List.of(), new Score(5, 79));

            assertThat(rescored)
                    .extracting(Rating::plusFound, Rating::minusFound)
                    .containsExactly(List.of(STAFF_SCOPE), List.of());
        }
    }

    @Nested
    class Validation {

        @Test
        void new_repeatedPlusNumber_throws() {
            CriteriaFixture fixture =
                    CriteriaFixture.create().withPlus(new Rule(1, "Lead", 1), new Rule(1, "Staff", 1));

            assertThatThrownBy(fixture::build)
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessage("Duplicate plus: 1");
        }

        @Test
        void new_repeatedHardRuleKey_throws() {
            HardRule office = new HardRule("office", "Office", null, "Office days not stated", null);
            CriteriaFixture fixture = CriteriaFixture.create().withHardRules(office, office);

            assertThatThrownBy(fixture::build)
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessage("Duplicate hard rule: office");
        }

        @Test
        void new_negativePlusWeight_throws() {
            CriteriaFixture fixture = CriteriaFixture.create().withPlus(new Rule(1, "Lead", -1));

            assertThatThrownBy(fixture::build)
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessage("Plus 1 has a negative weight -1");
        }

        @Test
        void new_positiveMinusWeight_throws() {
            CriteriaFixture fixture = CriteriaFixture.create().withMinus(new Rule(1, "Consulting", 1));

            assertThatThrownBy(fixture::build)
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessage("Minus 1 has a positive weight 1");
        }

        @Test
        void new_allWeightsZero_throws() {
            CriteriaFixture fixture =
                    CriteriaFixture.create().withPlus(new Rule(1, "Lead", 0)).withMinus(new Rule(5, "Red flag", 0));

            assertThatThrownBy(fixture::build)
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessage("At least one plus or minus needs a weight other than 0 for a score");
        }

        @ParameterizedTest
        @ValueSource(
                strings = {
                    "other",
                    "minus_1",
                    "minus_12",
                    "company_blocked",
                    "already_applied",
                    "quote_not_found",
                    "reapply_wait"
                })
        void hardRule_reservedKey_throws(String key) {
            assertThatThrownBy(() -> new HardRule(key, "Label", "Fail", null, null))
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessage("Hard rule key '" + key + "' is reserved");
        }

        @ParameterizedTest
        @ValueSource(strings = {"Language", "office days", "office-days", "_office"})
        void hardRule_keyNotLowerCaseWords_throws(String key) {
            assertThatThrownBy(() -> new HardRule(key, "Label", "Fail", null, null))
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessageContaining("is not lower case words joined by _");
        }

        @Test
        void hardRule_neitherFailNorUnclear_throws() {
            assertThatThrownBy(() -> new HardRule("office", "Office", " ", null, "Up to 3 days"))
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessage("Hard rule 'Office' needs 'fail', 'unclear' or both");
        }

        @Test
        void hardRule_blankPass_isNone() {
            assertThat(new HardRule("office", "Office", "5 days", null, " ").pass())
                    .isNull();
        }

        @ParameterizedTest
        @ValueSource(ints = {0, -1})
        void rule_numberBelowOne_throws(int n) {
            assertThatThrownBy(() -> new Rule(n, "Text", 1))
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessage("Rule numbers start at 1");
        }
    }
}
