package io.github.akolpako.jobscrawler.adapter.out.mongo.repository;

import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;

import io.github.akolpako.jobscrawler.adapter.out.mongo.Keys;
import io.github.akolpako.jobscrawler.adapter.out.mongo.RuleProposalDocument;
import io.github.akolpako.jobscrawler.application.port.out.proposal.DuplicateProposalException;
import io.github.akolpako.jobscrawler.application.port.out.proposal.RuleProposalRepository;
import io.github.akolpako.jobscrawler.application.port.out.shared.StoreRefusal;
import io.github.akolpako.jobscrawler.domain.proposal.ProposalStatus;
import io.github.akolpako.jobscrawler.domain.proposal.RuleProposal;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.bson.types.ObjectId;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.Sort;
import org.springframework.data.domain.Sort.Direction;
import org.springframework.data.mongodb.core.MongoOperations;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Repository;

@Repository
public class MongoRuleProposalRepository implements RuleProposalRepository {

    private static final Sort NEWEST_FIRST =
            Sort.by(Direction.DESC, "createdAt").and(Sort.by(Direction.DESC, "_id"));

    private final MongoOperations mongo;

    MongoRuleProposalRepository(MongoOperations mongo) {
        this.mongo = mongo;
    }

    @Override
    public RuleProposal insert(RuleProposal proposal) {
        if (proposal.id() != null || proposal.version() != null) {
            throw new IllegalArgumentException("Proposal " + proposal.id() + " is already stored");
        }
        try {
            return mongo.insert(RuleProposalDocument.from(proposal, new ObjectId().toHexString()))
                    .toDomain();
        } catch (DuplicateKeyException e) {
            throw new DuplicateProposalException(proposal.change().fingerprint(), e);
        }
    }

    @Override
    public RuleProposal update(RuleProposal proposal) {
        String id = proposal.id();
        if (id == null) {
            throw new IllegalArgumentException("Proposal is not stored yet");
        }
        Versioned.require(proposal.version(), "Proposal " + id);
        try {
            return Versioned.replace(
                            mongo, RuleProposalDocument.from(proposal, id), StoreRefusal.PROPOSAL_CHANGED.with(id))
                    .toDomain();
        } catch (DuplicateKeyException e) {
            throw new DuplicateProposalException(proposal.change().fingerprint(), e);
        }
    }

    @Override
    public Optional<RuleProposal> findById(String id) {
        return Optional.ofNullable(mongo.findById(id, RuleProposalDocument.class))
                .map(RuleProposalDocument::toDomain);
    }

    @Override
    public List<RuleProposal> findByChange(String fingerprint) {
        return find(
                query(where(RuleProposalDocument.FINGERPRINT).is(fingerprint)).with(NEWEST_FIRST));
    }

    @Override
    public List<RuleProposal> findAll(Collection<ProposalStatus> statuses, int limit) {
        Query query = statuses.isEmpty()
                ? new Query()
                : query(where(RuleProposalDocument.STATUS)
                        .in(statuses.stream().map(Keys::of).toList()));
        return find(query.with(NEWEST_FIRST).limit(limit));
    }

    @Override
    public int countPending() {
        return (int) mongo.count(
                query(where(RuleProposalDocument.STATUS).is(Keys.of(ProposalStatus.PENDING))),
                RuleProposalDocument.class);
    }

    private List<RuleProposal> find(Query query) {
        return mongo.find(query, RuleProposalDocument.class).stream()
                .map(RuleProposalDocument::toDomain)
                .toList();
    }
}
