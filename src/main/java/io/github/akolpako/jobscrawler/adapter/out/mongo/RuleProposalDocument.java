package io.github.akolpako.jobscrawler.adapter.out.mongo;

import io.github.akolpako.jobscrawler.domain.proposal.ChangeOp;
import io.github.akolpako.jobscrawler.domain.proposal.Decision;
import io.github.akolpako.jobscrawler.domain.proposal.DecisionChannel;
import io.github.akolpako.jobscrawler.domain.proposal.ProposalSource;
import io.github.akolpako.jobscrawler.domain.proposal.ProposalState;
import io.github.akolpako.jobscrawler.domain.proposal.ProposalStatus;
import io.github.akolpako.jobscrawler.domain.proposal.RuleChange;
import io.github.akolpako.jobscrawler.domain.proposal.RuleProposal;
import io.github.akolpako.jobscrawler.domain.proposal.RuleTarget;
import io.github.akolpako.jobscrawler.domain.proposal.RuleValue;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.bson.Document;
import org.jspecify.annotations.Nullable;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;

/**
 * A proposal, flat: {@code decidedAt} and {@code decidedVia} in every status but {@code pending}, {@code reason} when
 * the user gave one (always in {@code rejected}); an {@code accepted} one has either {@code appliedTo} or
 * {@code alreadyInPlace: true} (the rules held the change already, nothing was written).
 *
 * @param fingerprint {@link RuleChange#fingerprint()}, unique among the waiting proposals
 */
@org.springframework.data.mongodb.core.mapping.Document(RuleProposalDocument.COLLECTION)
public record RuleProposalDocument(
        @Id String id,
        Instant createdAt,
        String source,
        String evidence,
        int evidenceCount,
        ChangeDocument change,
        String fingerprint,
        @Nullable String previous,
        String status,
        @Nullable Instant decidedAt,
        @Nullable String decidedVia,
        @Nullable String reason,
        @Nullable Long appliedTo,
        @Nullable Boolean alreadyInPlace,
        @Version @Nullable Long version) {

    public static final String COLLECTION = "rule_proposals";
    public static final String FINGERPRINT = "fingerprint";
    public static final String STATUS = "status";

    public static RuleProposalDocument from(RuleProposal proposal, String id) {
        ProposalState state = proposal.state();
        Decision decision = state.decision().orElse(null);
        Long appliedTo = state instanceof ProposalState.Accepted accepted ? accepted.appliedTo() : null;
        Boolean inPlace = state instanceof ProposalState.AlreadyInPlace ? Boolean.TRUE : null;
        return new RuleProposalDocument(
                id,
                proposal.createdAt(),
                Keys.of(proposal.source()),
                proposal.evidence(),
                proposal.evidenceCount(),
                ChangeDocument.from(proposal.change()),
                proposal.change().fingerprint(),
                proposal.previous(),
                Keys.of(state.status()),
                decision == null ? null : decision.at(),
                decision == null ? null : Keys.of(decision.via()),
                decision == null ? null : decision.reason(),
                appliedTo,
                inPlace,
                proposal.version());
    }

    public RuleProposal toDomain() {
        return new RuleProposal(
                id,
                createdAt,
                Keys.parse(ProposalSource.class, source),
                evidence,
                evidenceCount,
                change.toDomain(),
                previous,
                state(),
                version);
    }

    private ProposalState state() {
        ProposalStatus parsed = Keys.parse(ProposalStatus.class, status);
        if (parsed == ProposalStatus.PENDING) {
            return new ProposalState.Pending();
        }
        Decision decision = new Decision(
                Objects.requireNonNull(decidedAt, () -> "Proposal " + id + " is " + status + " without decidedAt"),
                Keys.parse(
                        DecisionChannel.class,
                        Objects.requireNonNull(decidedVia, () -> "Proposal " + id + " has no decidedVia")),
                reason);
        return switch (parsed) {
            case PENDING -> new ProposalState.Pending();
            case ACCEPTED ->
                Boolean.TRUE.equals(alreadyInPlace)
                        ? new ProposalState.AlreadyInPlace(decision)
                        : new ProposalState.Accepted(
                                decision,
                                Objects.requireNonNull(
                                        appliedTo,
                                        () -> "Accepted proposal " + id + " has neither appliedTo nor alreadyInPlace"));
            case REJECTED -> new ProposalState.Rejected(decision);
            case OUTDATED -> new ProposalState.Outdated(decision);
        };
    }

    /**
     * @param key    absent for an add
     * @param before the rule as it was in its own format (a word as a string, a hard rule, plus or minus as a
     *               document); absent for an add
     * @param after  absent for a remove
     */
    record ChangeDocument(
            String target,
            String op,
            @Nullable String key,
            @Nullable Object before,
            @Nullable Object after) {

        static ChangeDocument from(RuleChange change) {
            return new ChangeDocument(
                    Keys.of(change.target()),
                    Keys.of(change.op()),
                    change.findKey().orElse(null),
                    change.findBefore().map(ChangeDocument::write).orElse(null),
                    change.findAfter().map(ChangeDocument::write).orElse(null));
        }

        RuleChange toDomain() {
            RuleTarget parsedTarget = Keys.parse(RuleTarget.class, target);
            return RuleChange.of(
                    parsedTarget,
                    Keys.parse(ChangeOp.class, op),
                    key,
                    read(before, parsedTarget),
                    read(after, parsedTarget));
        }

        private static Object write(RuleValue value) {
            return switch (value) {
                case RuleValue.TitleWord word -> word.word();
                case RuleValue.HardRuleValue rule ->
                    withoutNulls(new Document()
                            .append("key", rule.key())
                            .append("label", rule.label())
                            .append("fail", rule.fail())
                            .append("unclear", rule.unclear())
                            .append("pass", rule.pass())
                            .append("countries", rule.countries().isEmpty() ? null : rule.countries()));
                case RuleValue.ScoredRuleValue rule ->
                    withoutNulls(new Document()
                            .append("n", rule.n())
                            .append("text", rule.text())
                            .append("weight", rule.weight())
                            .append("label", rule.label()));
            };
        }

        private static Document withoutNulls(Document document) {
            document.values().removeIf(Objects::isNull);
            return document;
        }

        private static @Nullable RuleValue read(@Nullable Object stored, RuleTarget target) {
            if (stored == null) {
                return null;
            }
            return switch (target) {
                case HARD_RULE -> hardRule(asDocument(stored));
                case PLUS, MINUS -> scoredRule(asDocument(stored));
                case TITLE_PASS, TITLE_FAIL, TITLE_OVERRIDE -> new RuleValue.TitleWord((String) stored);
            };
        }

        /** Spring Data reads a document under a field of type {@code Object} as a map. */
        private static Document asDocument(Object stored) {
            Document document = new Document();
            ((Map<?, ?>) stored).forEach((name, value) -> document.put(String.valueOf(name), value));
            return document;
        }

        private static RuleValue hardRule(Document rule) {
            return new RuleValue.HardRuleValue(
                    rule.getString("key"),
                    Objects.requireNonNull(rule.getString("label"), "label of a hard rule"),
                    rule.getString("fail"),
                    rule.getString("unclear"),
                    rule.getString("pass"),
                    countries(rule.get("countries")));
        }

        private static List<String> countries(@Nullable Object stored) {
            if (stored == null) {
                return List.of();
            }
            return ((List<?>) stored).stream().map(String::valueOf).toList();
        }

        private static RuleValue scoredRule(Document rule) {
            return new RuleValue.ScoredRuleValue(
                    rule.getInteger("n"),
                    Objects.requireNonNull(rule.getString("text"), "text of a rule"),
                    Objects.requireNonNull(rule.getInteger("weight"), "weight of a rule"),
                    rule.getString("label"));
        }
    }
}
