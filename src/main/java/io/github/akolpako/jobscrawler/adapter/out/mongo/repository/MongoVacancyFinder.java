package io.github.akolpako.jobscrawler.adapter.out.mongo.repository;

import static org.springframework.data.mongodb.core.query.Criteria.where;

import io.github.akolpako.jobscrawler.adapter.out.mongo.CompanyDocument;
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
import java.util.Objects;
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

    private static final Document CLOSED_AT_EXPRESSION = lastMoveTo(VacancyStatus.CLOSED);

    private static final String SHORTLISTED_AT = "shortlistedAt";

    private static final Document SHORTLISTED_AT_EXPRESSION = lastMoveTo(VacancyStatus.SHORTLISTED);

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
                context -> new Document(
                        "$addFields",
                        new Document(CLOSED_AT, CLOSED_AT_EXPRESSION)
                                .append(SHORTLISTED_AT, SHORTLISTED_AT_EXPRESSION)),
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
                                "marks",
                                "flags",
                                CLOSED_AT,
                                SHORTLISTED_AT)
                        .and("filter.rules")
                        .as("rules"),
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

    /** When the history last moved to {@code status}; {@code null} for a vacancy that never did. */
    private static Document lastMoveTo(VacancyStatus status) {
        Document moves = new Document(
                "$filter",
                new Document()
                        .append("input", "$history")
                        .append("as", "change")
                        .append("cond", new Document("$eq", List.of("$$change.to", Keys.of(status)))));
        return new Document(
                "$max",
                new Document(
                        "$map",
                        new Document()
                                .append("input", moves)
                                .append("as", "change")
                                .append("in", "$$change.at")));
    }

    /** Newest first; within one band or the watch list the best score first. */
    private static Sort order(VacancySearch search) {
        Sort newest = Sort.by(Sort.Order.desc("postedAt"), Sort.Order.desc("_id"));
        String group = search.group();
        return group == null || VacancySearch.RATED_GROUP.equals(group)
                ? newest
                : Sort.by(Sort.Order.desc("rating.score")).and(newest);
    }

    private Criteria criteria(VacancySearch search) {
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
        byText(search.text()).ifPresent(parts::add);
        return parts.isEmpty() ? new Criteria() : new Criteria().andOperator(parts);
    }

    /**
     * The role or the site's company name holds the text, or the vacancy is linked to a company whose name or an alias
     * holds it: a renamed company is found by its new name and by the old one.
     */
    private Optional<Criteria> byText(@Nullable String text) {
        if (text == null || text.isBlank()) {
            return Optional.empty();
        }
        Pattern part = Pattern.compile(Pattern.quote(text.strip()), Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
        List<String> companyIds = mongo
                .find(
                        Query.query(new Criteria()
                                .orOperator(
                                        where("name").regex(part),
                                        where("aliases").regex(part))),
                        CompanyDocument.class)
                .stream()
                .map(CompanyDocument::id)
                .filter(Objects::nonNull)
                .toList();
        return Optional.of(new Criteria()
                .orOperator(
                        where("role").regex(part),
                        where("company").regex(part),
                        where("companyId").in(companyIds)));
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
     * @param marks    absent unless the agent marked the vacancy
     * @param flags    absent unless the vacancy has system flags
     * @param closedAt {@code null} for a vacancy that never closed
     * @param shortlistedAt {@code null} for a vacancy the user never shortlisted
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
            @Nullable List<VacancyDocument.MarkDocument> marks,
            @Nullable List<String> flags,
            @Nullable String titleMatch,
            @Nullable Boolean watched,
            @Nullable Instant closedAt,
            @Nullable Instant shortlistedAt) {

        VacancySummary toSummary() {
            String date = postedAt;
            List<String> places = placeIds;
            VacancyDocument.RatingDocument rated = rating;
            List<VacancyDocument.MarkDocument> marked = marks;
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
                    marked == null
                            ? List.of()
                            : marked.stream()
                                    .map(VacancyDocument.MarkDocument::toDomain)
                                    .toList(),
                    flags == null ? List.of() : flags,
                    titleMatch,
                    Boolean.TRUE.equals(watched),
                    closedAt,
                    shortlistedAt);
        }
    }
}
