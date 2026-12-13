package io.github.akolpako.jobscrawler.adapter.out.mongo.repository;

import static org.springframework.data.mongodb.core.query.Criteria.where;

import io.github.akolpako.jobscrawler.adapter.out.mongo.Keys;
import io.github.akolpako.jobscrawler.adapter.out.mongo.VacancyDocument;
import io.github.akolpako.jobscrawler.application.port.out.shared.Paging;
import io.github.akolpako.jobscrawler.application.port.out.shared.ResultPage;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyFinder;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancySearch;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancySummary;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;
import org.bson.Document;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoOperations;
import org.springframework.data.mongodb.core.aggregation.Aggregation;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Repository;

/**
 * Reads only the fields of a summary: texts and histories stay in the database. Lists the newest postings first, by
 * the earliest {@code postedAt} of a vacancy's sources as the review does; postings without a date come last, and
 * among equal dates the vacancy stored last comes first.
 */
@Repository
public class MongoVacancyFinder implements VacancyFinder {

    private static final String CLOSED_AT = "closedAt";

    /** The statuses a vacancy is in while the user prepares its application. */
    private static final List<VacancyStatus> IN_PREPARATION =
            List.of(VacancyStatus.SHORTLISTED, VacancyStatus.PREPARING, VacancyStatus.PREPARED);

    /** The latest move of the history to {@code closed}; {@code null} for a vacancy that never closed. */
    private static final Document CLOSED_AT_EXPRESSION = new Document(
            "$max",
            new Document(
                    "$map",
                    new Document()
                            .append(
                                    "input",
                                    new Document(
                                            "$filter",
                                            new Document()
                                                    .append("input", "$history")
                                                    .append("as", "change")
                                                    .append(
                                                            "cond",
                                                            new Document(
                                                                    "$eq",
                                                                    List.of(
                                                                            "$$change.to",
                                                                            Keys.of(VacancyStatus.CLOSED))))))
                            .append("as", "change")
                            .append("in", "$$change.at")));

    private final MongoOperations mongo;

    MongoVacancyFinder(MongoOperations mongo) {
        this.mongo = mongo;
    }

    @Override
    public ResultPage<VacancySummary> search(VacancySearch search, Paging paging) {
        return page(criteria(search), order(search), paging);
    }

    @Override
    public ResultPage<VacancySummary> closedInPreparationSince(Instant since, Paging paging) {
        Criteria closed = where("status")
                .is(Keys.of(VacancyStatus.CLOSED))
                .and("history")
                .elemMatch(where("to")
                        .is(Keys.of(VacancyStatus.CLOSED))
                        .and("from")
                        .in(IN_PREPARATION.stream().map(Keys::of).toList())
                        .and("at")
                        .gt(since));
        return page(closed, Sort.by(Sort.Order.desc(CLOSED_AT), Sort.Order.desc("_id")), paging);
    }

    private ResultPage<VacancySummary> page(Criteria criteria, Sort order, Paging paging) {
        long total = mongo.count(Query.query(criteria), VacancyDocument.COLLECTION);
        Aggregation page = Aggregation.newAggregation(
                Aggregation.match(criteria),
                context -> new Document("$addFields", new Document(CLOSED_AT, CLOSED_AT_EXPRESSION)),
                Aggregation.project(
                                "company",
                                "companyId",
                                "role",
                                "city",
                                "placeIds",
                                "status",
                                "sources",
                                "attrs",
                                "titleMatch",
                                VacancyDocument.WATCHED,
                                "rating",
                                "criteriaVersion",
                                "flags",
                                CLOSED_AT)
                        .and("filter.rules")
                        .as("rules")
                        .and("marks.key")
                        .as("markKeys"),
                context ->
                        new Document("$addFields", new Document("postedAt", new Document("$min", "$sources.postedAt"))),
                Aggregation.sort(order),
                Aggregation.skip(paging.offset()),
                Aggregation.limit(paging.size()));
        List<VacancySummary> items =
                mongo.aggregate(page, VacancyDocument.COLLECTION, SummaryDocument.class).getMappedResults().stream()
                        .map(SummaryDocument::toSummary)
                        .toList();
        return new ResultPage<>(items, paging, total);
    }

    /** Newest first; within one band or the watch list the best score first. */
    private static Sort order(VacancySearch search) {
        Sort newest = Sort.by(Sort.Order.desc("postedAt"), Sort.Order.desc("_id"));
        String group = search.group();
        return group == null || VacancySearch.RATED_GROUP.equals(group)
                ? newest
                : Sort.by(Sort.Order.desc("rating.score")).and(newest);
    }

    private static Criteria criteria(VacancySearch search) {
        List<Criteria> parts = new ArrayList<>();
        if (!search.statuses().isEmpty()) {
            parts.add(
                    where("status").in(search.statuses().stream().map(Keys::of).toList()));
        }
        String source = search.source();
        if (source != null) {
            parts.add(where("sources.source").is(source));
        }
        Instant evaluatedSince = search.evaluatedSince();
        if (evaluatedSince != null) {
            parts.add(where("evaluatedAt").gte(evaluatedSince));
        }
        byGroup(search.group()).ifPresent(parts::add);
        String companyId = search.companyId();
        if (companyId != null) {
            parts.add(where("companyId").is(companyId));
        }
        String criterion = search.criterion();
        if (criterion != null) {
            parts.add(where(VacancyDocument.FILTER_RULE).is(criterion));
        }
        String launchId = search.launchId();
        if (launchId != null) {
            parts.add(where("launchId").is(launchId));
        }
        if (search.untranslated()) {
            parts.add(where("translation").exists(false));
        }
        String text = search.text();
        if (text != null && !text.isBlank()) {
            Pattern part =
                    Pattern.compile(Pattern.quote(text.strip()), Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
            parts.add(new Criteria()
                    .orOperator(where("role").regex(part), where("company").regex(part)));
        }
        return parts.isEmpty() ? new Criteria() : new Criteria().andOperator(parts);
    }

    /** A band leaves out the vacancies on the watch list, which make the watch group with their ratings. */
    private static Optional<Criteria> byGroup(@Nullable String group) {
        if (VacancySearch.WATCH_GROUP.equals(group)) {
            return Optional.of(
                    where("rating").ne(null).and(VacancyDocument.WATCHED).is(true));
        }
        if (group == null) {
            return Optional.empty();
        }
        if (VacancySearch.RATED_GROUP.equals(group)) {
            return Optional.of(where("rating").ne(null));
        }
        return Optional.of(
                where("rating.group").is(group).and(VacancyDocument.WATCHED).ne(true));
    }

    /**
     * @param placeIds absent in documents stored before places
     * @param postedAt ISO date string, as the sources store it
     * @param watched  absent unless the user watches the vacancy
     * @param rules    absent unless the vacancy was filtered out
     * @param markKeys absent unless the agent marked the vacancy
     * @param flags    absent unless the vacancy has system flags
     * @param closedAt {@code null} for a vacancy that never closed
     */
    record SummaryDocument(
            String id,
            @Nullable String company,
            @Nullable String companyId,
            String role,
            @Nullable String city,
            @Nullable List<String> placeIds,
            String status,
            List<VacancyDocument.SourceRefDocument> sources,
            VacancyDocument.AttrsDocument attrs,
            @Nullable String postedAt,
            VacancyDocument.@Nullable RatingDocument rating,
            @Nullable Integer criteriaVersion,
            @Nullable List<VacancyDocument.RuleDocument> rules,
            @Nullable List<String> markKeys,
            @Nullable List<String> flags,
            @Nullable String titleMatch,
            @Nullable Boolean watched,
            @Nullable Instant closedAt) {

        VacancySummary toSummary() {
            String date = postedAt;
            List<String> places = placeIds;
            VacancyDocument.RatingDocument rated = rating;
            return new VacancySummary(
                    id,
                    company,
                    companyId,
                    role,
                    city,
                    places == null ? List.of() : places,
                    Keys.parse(VacancyStatus.class, status),
                    sources.stream()
                            .map(VacancyDocument.SourceRefDocument::toDomain)
                            .toList(),
                    attrs.toDomain(),
                    date == null ? null : LocalDate.parse(date),
                    rated == null ? null : rated.toDomain(),
                    criteriaVersion,
                    VacancyDocument.RuleDocument.toDomain(rules),
                    markKeys == null ? List.of() : markKeys,
                    flags == null ? List.of() : flags,
                    titleMatch,
                    Boolean.TRUE.equals(watched),
                    closedAt);
        }
    }
}
