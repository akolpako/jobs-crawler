package io.github.akolpako.jobscrawler.domain.fixture;

import io.github.akolpako.jobscrawler.domain.evaluation.Criteria;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria.HardRule;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria.Rule;
import io.github.akolpako.jobscrawler.domain.evaluation.CriteriaVersion;
import java.time.Instant;
import java.util.List;
import java.util.stream.Stream;

/**
 * The user's criteria in shape, with salary figures left out and the user's trial weights (plus 2, 3, 1, 1, 2; minus
 * -2, -3, -1, -2 and the red flag minus 5 at -2): raw scores from -10 to 9, no plus and no minus scores 53. Hard
 * rules: {@code role} and {@code level} reject, {@code language} rejects and marks, {@code office} and {@code client}
 * only mark.
 */
public final class CriteriaFixture {

    private List<HardRule> hardRules = List.of(
            new HardRule(
                    "role",
                    "Role",
                    "Pure management, frontend, QA",
                    null,
                    "Backend or full-stack with Java in the main stack"),
            new HardRule("level", "Level", "Junior, Mid", null, "Senior, Lead, Staff, Principal"),
            new HardRule(
                    "language",
                    "Language",
                    "German or French B2+ required",
                    "German or French text, no language requirement",
                    "English at work"),
            new HardRule("office", "Office", null, "Office days not stated", null),
            new HardRule("client", "Client", null, "Agency without the client's name", null));
    private List<Rule> plus = List.of(
            new Rule(1, "Lead, Staff or Principal scope", 2),
            new Rule(2, "Java, Spring, Kafka", 3),
            new Rule(3, "Payments, regulated systems, customer data, transport", 1),
            new Rule(4, "Product company", 1),
            new Rule(5, "Published range reaches the target", 2));
    private List<Rule> minus = List.of(
            new Rule(1, "Published ceiling below the target", -2),
            new Rule(2, "Consulting or body leasing", -3),
            new Rule(3, "Commute: 3 office days outside the home city", -1),
            new Rule(4, "Full-stack with a large frontend share", -2),
            new Rule(5, "Company red flags in the last 12 months", -2));

    private String notes = "";

    private CriteriaFixture() {}

    public static CriteriaFixture create() {
        return new CriteriaFixture();
    }

    public CriteriaFixture withHardRules(HardRule... hardRules) {
        this.hardRules = List.of(hardRules);
        return this;
    }

    /** Adds the hard rule {@code country}, which rejects an office outside {@code countries}. */
    public CriteriaFixture withCountryRule(String... countries) {
        this.hardRules = Stream.concat(
                        hardRules.stream(),
                        Stream.of(new HardRule(
                                "country",
                                "Country",
                                "Office outside the allowed countries",
                                null,
                                null,
                                List.of(countries))))
                .toList();
        return this;
    }

    public CriteriaFixture withPlus(Rule... plus) {
        this.plus = List.of(plus);
        return this;
    }

    /** Changes the weight of plus rule {@code n} and keeps the rest. */
    public CriteriaFixture withPlusWeight(int n, int weight) {
        this.plus = plus.stream()
                .map(rule -> rule.n() == n ? new Rule(rule.n(), rule.text(), weight, rule.label()) : rule)
                .toList();
        return this;
    }

    public CriteriaFixture withMinus(Rule... minus) {
        this.minus = List.of(minus);
        return this;
    }

    public CriteriaFixture withNotes(String notes) {
        this.notes = notes;
        return this;
    }

    public Criteria build() {
        return new Criteria(hardRules, plus, minus, notes);
    }

    /** These criteria as the first stored version, created at {@code createdAt}. */
    public CriteriaVersion firstVersion(Instant createdAt) {
        return CriteriaVersion.first(build(), createdAt);
    }
}
