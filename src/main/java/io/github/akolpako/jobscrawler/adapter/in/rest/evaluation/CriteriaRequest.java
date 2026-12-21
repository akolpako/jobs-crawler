package io.github.akolpako.jobscrawler.adapter.in.rest.evaluation;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.Requests;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.RestRefusal;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * New criteria to save; {@code createdAt}, {@code lowest}, {@code highest} and {@code bands} of a body are ignored.
 *
 * @param version the active version the criteria were made from, {@code 0} while none are saved; required, and a
 *     save over another one is refused with 409
 */
record CriteriaRequest(
        @Nullable List<@Nullable HardRuleRequest> hardRules,
        @Nullable List<@Nullable CriteriaRuleRequest> plus,
        @Nullable List<@Nullable CriteriaRuleRequest> minus,
        @Nullable String notes,
        @Nullable Integer version) {

    int over() {
        return Requests.required(version, "version");
    }

    Criteria toDomain() {
        List<@Nullable HardRuleRequest> rules = Requests.required(hardRules, "hardRules");
        List<@Nullable CriteriaRuleRequest> pluses = Requests.required(plus, "plus");
        List<@Nullable CriteriaRuleRequest> minuses = Requests.required(minus, "minus");
        String text = notes == null ? "" : notes;
        return Requests.build(
                RestRefusal.INVALID_CRITERIA,
                () -> new Criteria(hardRules(rules), rules(pluses, "plus"), rules(minuses, "minus"), text));
    }

    /** The rules as given; a rule without a key gets one made of its label, unlike the keys of the others. */
    private static List<Criteria.HardRule> hardRules(List<@Nullable HardRuleRequest> rules) {
        List<HardRuleRequest> given = rules.stream()
                .map(rule -> Requests.required(rule, "hardRules[]"))
                .toList();
        Set<String> taken = new HashSet<>();
        for (HardRuleRequest rule : given) {
            String key = rule.key();
            if (key != null && !key.isBlank()) {
                taken.add(key);
            }
        }
        List<Criteria.HardRule> result = new ArrayList<>();
        for (HardRuleRequest rule : given) {
            String label = Requests.required(rule.label(), "hardRules[].label");
            String key = rule.key();
            if (key == null || key.isBlank()) {
                key = Criteria.HardRule.keyFor(label, taken);
                taken.add(key);
            }
            List<String> countries = rule.countries();
            result.add(new Criteria.HardRule(
                    key, label, rule.fail(), rule.unclear(), rule.pass(), countries == null ? List.of() : countries));
        }
        return result;
    }

    private static List<Criteria.Rule> rules(List<@Nullable CriteriaRuleRequest> rules, String field) {
        return rules.stream()
                .map(rule -> {
                    CriteriaRuleRequest given = Requests.required(rule, field + "[]");
                    return new Criteria.Rule(
                            Requests.required(given.n(), field + "[].n"),
                            Requests.required(given.text(), field + "[].text"),
                            Requests.required(given.weight(), field + "[].weight"),
                            given.label());
                })
                .toList();
    }
}
