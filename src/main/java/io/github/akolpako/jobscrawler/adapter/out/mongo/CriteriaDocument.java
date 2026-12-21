package io.github.akolpako.jobscrawler.adapter.out.mongo;

import io.github.akolpako.jobscrawler.domain.evaluation.Criteria;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria.HardRule;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria.Rule;
import io.github.akolpako.jobscrawler.domain.evaluation.CriteriaVersion;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * One version of the criteria, flat: the version fields and the rules side by side. The version number is the
 * {@code _id}, so two saves cannot take the same number. There is no {@code active} field: the newest version is
 * active. Only the format with hard rules is read; a version saved before it has no {@code hardRules} and is
 * refused: such a database is cleaned, not migrated.
 *
 * @param version   {@code null} only in a {@code config} archive, whose criteria are saved as a new version
 * @param createdAt {@code null} only in a {@code config} archive
 * @param hardRules {@code null} in a version saved before hard rules
 * @param notes     {@code null} reads as no notes
 */
@Document(CriteriaDocument.COLLECTION)
public record CriteriaDocument(
        @Id @Nullable Integer version,
        @Nullable Instant createdAt,
        @Nullable List<HardRuleDocument> hardRules,
        List<RuleDocument> plus,
        List<RuleDocument> minus,
        @Nullable String notes) {

    public static final String COLLECTION = "criteria";

    public static CriteriaDocument from(CriteriaVersion version) {
        return from(version.version(), version.createdAt(), version.criteria());
    }

    /** The rules without a version, as a {@code config} archive carries them. */
    public static CriteriaDocument from(Criteria criteria) {
        return from(null, null, criteria);
    }

    private static CriteriaDocument from(@Nullable Integer version, @Nullable Instant createdAt, Criteria criteria) {
        return new CriteriaDocument(
                version,
                createdAt,
                criteria.hardRules().stream().map(HardRuleDocument::from).toList(),
                criteria.plus().stream().map(RuleDocument::from).toList(),
                criteria.minus().stream().map(RuleDocument::from).toList(),
                criteria.notes());
    }

    public CriteriaVersion toDomain() {
        return new CriteriaVersion(
                Objects.requireNonNull(version, "version"),
                Objects.requireNonNull(createdAt, "createdAt"),
                toCriteria());
    }

    /**
     * The rules without their version, as a {@code config} archive carries them.
     *
     * @throws IllegalStateException when the version was saved before hard rules
     */
    public Criteria toCriteria() {
        List<HardRuleDocument> rules = hardRules;
        if (rules == null) {
            throw new IllegalStateException("Criteria version " + version + " has no hardRules: it was saved before "
                    + "hard rules and is not read. Load the criteria from a preset in the new format");
        }
        String text = notes;
        return new Criteria(
                rules.stream().map(HardRuleDocument::toDomain).toList(),
                plus.stream().map(RuleDocument::toDomain).toList(),
                minus.stream().map(RuleDocument::toDomain).toList(),
                text == null ? "" : text);
    }

    /**
     * @param fail, unclear, pass absent when the rule has none
     * @param countries absent when the rule names none, as in every document written before the field
     */
    record HardRuleDocument(
            String key,
            String label,
            @Nullable String fail,
            @Nullable String unclear,
            @Nullable String pass,
            @Nullable List<String> countries) {

        static HardRuleDocument from(HardRule rule) {
            return new HardRuleDocument(
                    rule.key(),
                    rule.label(),
                    rule.fail(),
                    rule.unclear(),
                    rule.pass(),
                    rule.countries().isEmpty() ? null : rule.countries());
        }

        HardRule toDomain() {
            List<String> codes = countries;
            return new HardRule(key, label, fail, unclear, pass, codes == null ? List.of() : codes);
        }
    }

    /** @param label absent when the rule has none */
    record RuleDocument(
            int n, String text, int weight, @Nullable String label) {

        static RuleDocument from(Rule rule) {
            return new RuleDocument(rule.n(), rule.text(), rule.weight(), rule.label());
        }

        Rule toDomain() {
            return new Rule(n, text, weight, label);
        }
    }
}
