package io.github.akolpako.jobscrawler.adapter.in.rest.evaluation;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.Requests;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * New criteria to save; {@code version}, {@code createdAt}, {@code lowest}, {@code highest} and {@code bands} of
 * a body are ignored.
 */
record CriteriaRequest(
        @Nullable List<@Nullable HardRuleBody> hardRules,
        @Nullable List<@Nullable CriteriaRuleBody> plus,
        @Nullable List<@Nullable CriteriaRuleBody> minus,
        @Nullable String notes) {

    Criteria toDomain() {
        List<@Nullable HardRuleBody> rules = Requests.required(hardRules, "hardRules");
        List<@Nullable CriteriaRuleBody> pluses = Requests.required(plus, "plus");
        List<@Nullable CriteriaRuleBody> minuses = Requests.required(minus, "minus");
        String text = notes == null ? "" : notes;
        return Requests.build(
                "criteria", () -> new Criteria(hardRules(rules), rules(pluses, "plus"), rules(minuses, "minus"), text));
    }

    /** The rules as given; a rule without a key gets one made of its label, unlike the keys of the others. */
    private static List<Criteria.HardRule> hardRules(List<@Nullable HardRuleBody> rules) {
        List<HardRuleBody> given = rules.stream()
                .map(rule -> Requests.required(rule, "hardRules[]"))
                .toList();
        Set<String> taken = new HashSet<>();
        for (HardRuleBody rule : given) {
            String key = rule.key();
            if (key != null && !key.isBlank()) {
                taken.add(key);
            }
        }
        List<Criteria.HardRule> result = new ArrayList<>();
        for (HardRuleBody rule : given) {
            String label = Requests.required(rule.label(), "hardRules[].label");
            String key = rule.key();
            if (key == null || key.isBlank()) {
                key = Criteria.HardRule.keyFor(label, taken);
                taken.add(key);
            }
            result.add(new Criteria.HardRule(key, label, rule.fail(), rule.unclear(), rule.pass()));
        }
        return result;
    }

    private static List<Criteria.Rule> rules(List<@Nullable CriteriaRuleBody> rules, String field) {
        return rules.stream()
                .map(rule -> {
                    CriteriaRuleBody given = Requests.required(rule, field + "[]");
                    return new Criteria.Rule(
                            Requests.required(given.n(), field + "[].n"),
                            Requests.required(given.text(), field + "[].text"),
                            Requests.required(given.weight(), field + "[].weight"),
                            given.label());
                })
                .toList();
    }
}
