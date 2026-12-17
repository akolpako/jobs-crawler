package io.github.akolpako.jobscrawler.adapter.out.mongo;

import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyTrace;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria;
import io.github.akolpako.jobscrawler.domain.evaluation.FilterResult;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Objects;
import org.bson.Document;
import org.bson.types.ObjectId;
import org.jspecify.annotations.Nullable;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.query.Query;

/**
 * The part of a vacancy document a {@link VacancyTrace} needs: the statistics read every vacancy, and texts, sources
 * and ratings in full would make that read several times slower. Fields of another status are not read, as in
 * {@link VacancyDocument#toDomain()}.
 */
public record TraceDocument(
        @Id String id,
        @Nullable String companyId,
        @Nullable String company,
        String role,
        String status,
        List<VacancyDocument.StatusChangeDocument> history,
        @Nullable String titleMatch,
        VacancyDocument.@Nullable FilterDocument filter,
        @Nullable GroupDocument rating,
        @Nullable String rejectReason,
        @Nullable String rejectLabel,
        VacancyDocument.@Nullable LeaseDocument lease,
        @Nullable List<VacancyDocument.MarkDocument> marks,
        @Nullable Instant evaluatedAt,
        @Nullable Boolean watched,
        VacancyDocument.@Nullable DuplicateLinkDocument duplicateOf) {

    /** Every vacancy, with the fields of a trace only. */
    public static Query all() {
        Query all = new Query();
        all.fields()
                .include(
                        "companyId",
                        "company",
                        "role",
                        "status",
                        "history",
                        "titleMatch",
                        "filter",
                        "rating.group",
                        "rejectReason",
                        "rejectLabel",
                        "lease",
                        "marks",
                        "evaluatedAt",
                        VacancyDocument.WATCHED,
                        "duplicateOf");
        return all;
    }

    /**
     * Reads a document projected by {@link #all()} by hand: the mapping converter took most of the time of reading
     * thousands of vacancies.
     */
    public static TraceDocument read(Document stored) {
        Document filter = stored.get("filter", Document.class);
        Document rating = stored.get("rating", Document.class);
        Document lease = stored.get("lease", Document.class);
        List<Document> marks = stored.getList("marks", Document.class);
        Document link = stored.get("duplicateOf", Document.class);
        Date evaluatedAt = stored.getDate("evaluatedAt");
        return new TraceDocument(
                id(Objects.requireNonNull(stored.get("_id"), "vacancy without _id")),
                stored.getString("companyId"),
                stored.getString("company"),
                required(stored, "role"),
                required(stored, "status"),
                Objects.requireNonNull(stored.getList("history", Document.class), "vacancy without history").stream()
                        .map(TraceDocument::change)
                        .toList(),
                stored.getString("titleMatch"),
                filter == null ? null : VacancyDocument.FilterDocument.read(filter),
                rating == null ? null : new GroupDocument(required(rating, "group")),
                stored.getString("rejectReason"),
                stored.getString("rejectLabel"),
                lease == null ? null : lease(lease),
                marks == null ? null : marks.stream().map(TraceDocument::mark).toList(),
                evaluatedAt == null ? null : evaluatedAt.toInstant(),
                stored.getBoolean(VacancyDocument.WATCHED),
                link == null ? null : link(link));
    }

    /** The hexadecimal form of an {@code ObjectId}, as the mapping converter gives it, or a string id as it is. */
    public static String id(Object stored) {
        return stored instanceof ObjectId objectId ? objectId.toHexString() : stored.toString();
    }

    private static String required(Document stored, String field) {
        return Objects.requireNonNull(stored.getString(field), () -> "vacancy field without value: " + field);
    }

    private static VacancyDocument.StatusChangeDocument change(Document change) {
        return new VacancyDocument.StatusChangeDocument(
                Objects.requireNonNull(change.getDate("at"), "status change without at")
                        .toInstant(),
                change.getString("from"),
                required(change, "to"),
                required(change, "by"),
                change.getList("rules", String.class),
                change.getString("closedReason"));
    }

    private static VacancyDocument.MarkDocument mark(Document mark) {
        return new VacancyDocument.MarkDocument(required(mark, "key"), mark.getString("text"));
    }

    private static VacancyDocument.LeaseDocument lease(Document lease) {
        return new VacancyDocument.LeaseDocument(
                required(lease, "batchId"),
                required(lease, "queue"),
                Objects.requireNonNull(lease.getInteger("criteriaVersion"), "lease without criteriaVersion"),
                Objects.requireNonNull(lease.getDate("expiresAt"), "lease without expiresAt")
                        .toInstant());
    }

    private static VacancyDocument.DuplicateLinkDocument link(Document link) {
        return new VacancyDocument.DuplicateLinkDocument(
                required(link, "vacancyId"),
                Objects.requireNonNull(link.get("similarity", Number.class), "duplicate link without similarity")
                        .doubleValue(),
                required(link, "kind"));
    }

    public VacancyTrace toTrace() {
        VacancyStatus parsed = Keys.parse(VacancyStatus.class, status);
        VacancyDocument.FilterDocument storedFilter = filter;
        FilterResult result = storedFilter == null ? null : storedFilter.toDomain();
        GroupDocument storedRating = rating;
        VacancyDocument.LeaseDocument storedLease = lease;
        VacancyDocument.DuplicateLinkDocument storedLink = duplicateOf;
        if (parsed == VacancyStatus.REJECTED) {
            Objects.requireNonNull(rejectReason, () -> "Rejected vacancy " + id + " has no rejectReason");
        }
        return new VacancyTrace(
                id,
                companyId,
                company,
                role,
                parsed,
                history.stream()
                        .map(VacancyDocument.StatusChangeDocument::toDomain)
                        .toList(),
                parsed == VacancyStatus.TITLE_REJECTED ? titleMatch : null,
                parsed == VacancyStatus.FILTERED && result != null ? result.ruleKeys() : List.of(),
                result == null || storedRating == null ? null : storedRating.group(),
                parsed == VacancyStatus.REJECTED ? rejectReason : null,
                parsed == VacancyStatus.REJECTED ? rejectLabel : null,
                storedLease == null ? null : storedLease.toDomain(),
                result == null || result.companyBlocked() ? null : otherMark(),
                result == null ? null : evaluatedAt,
                Boolean.TRUE.equals(watched),
                storedLink == null ? null : storedLink.toDomain());
    }

    private @Nullable String otherMark() {
        List<VacancyDocument.MarkDocument> stored = marks;
        return stored == null
                ? null
                : stored.stream()
                        .filter(mark -> Criteria.OTHER.equals(mark.key()))
                        .map(VacancyDocument.MarkDocument::text)
                        .filter(Objects::nonNull)
                        .findFirst()
                        .orElse(null);
    }

    /** The group of a rating. */
    record GroupDocument(String group) {}
}
