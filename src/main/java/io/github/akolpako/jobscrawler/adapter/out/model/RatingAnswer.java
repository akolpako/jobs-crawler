package io.github.akolpako.jobscrawler.adapter.out.model;

import io.github.akolpako.jobscrawler.application.port.in.evaluation.RatingSubmission;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria;
import io.github.akolpako.jobscrawler.domain.evaluation.Finding;
import io.github.akolpako.jobscrawler.domain.evaluation.MinusQuote;
import io.github.akolpako.jobscrawler.domain.evaluation.RatingRejection;
import io.github.akolpako.jobscrawler.domain.evaluation.RatingVerdict;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * The input of the tool {@code submit_rating}, in the shape of the input of {@code evaluation_submit_rating} without
 * the batch id. Turned into submissions it is checked as the agent's are; what fails goes back to the model
 * to correct.
 */
record RatingAnswer(@Nullable List<RatingJson> ratings) {

    /** The ratings item by item; a rating not in shape fails only its own vacancy. */
    AnswerParts<RatingSubmission> submissions() {
        List<RatingJson> given = ratings;
        return AnswerParts.read(
                given == null ? List.of() : given,
                rating -> ReplyFields.required(rating.vacancyId(), "vacancyId"),
                RatingJson::toSubmission);
    }

    record RatingJson(
            @Nullable String vacancyId,
            @Nullable List<Integer> plus,
            @Nullable List<Integer> minus,
            @Nullable List<String> marks,
            @Nullable String other,
            @Nullable String summary,
            @Nullable RejectJson reject,
            @Nullable List<QuoteJson> minusQuotes,
            @Nullable List<FindingJson> plusFound,
            @Nullable List<FindingJson> minusFound) {

        RatingSubmission toSubmission() {
            String id = ReplyFields.required(vacancyId, "vacancyId");
            try {
                RejectJson rejection = reject;
                if (rejection != null && !rejection.isBlank()) {
                    return new RatingSubmission(id, rejection.toDomain());
                }
                return new RatingSubmission(
                        id,
                        new RatingVerdict(
                                orEmpty(plus),
                                orEmpty(minus),
                                givenMarks(),
                                ReplyFields.nonBlank(summary, "summary"),
                                quotes(),
                                findings(plusFound, "plusFound"),
                                findings(minusFound, "minusFound")));
            } catch (InvalidValueException | MalformedReplyException e) {
                throw new MalformedReplyException("Vacancy " + id + ": " + e.getMessage());
            }
        }

        private List<Criteria.Mark> givenMarks() {
            List<Criteria.Mark> all = new ArrayList<>();
            orEmpty(marks).stream()
                    .filter(key -> !Criteria.OTHER.equals(key))
                    .forEach(key -> all.add(Criteria.Mark.of(ReplyFields.nonBlank(key, "marks"))));
            String own = other;
            if (own != null && !own.isBlank()) {
                all.add(Criteria.Mark.other(own));
            }
            return all;
        }

        private List<MinusQuote> quotes() {
            return orEmpty(minusQuotes).stream().map(QuoteJson::toDomain).toList();
        }

        private static List<Finding> findings(@Nullable List<FindingJson> given, String field) {
            return orEmpty(given).stream().map(found -> found.toDomain(field)).toList();
        }
    }

    record RejectJson(
            @Nullable String criterion,
            @Nullable String quote,
            @Nullable String found) {

        private static final String WHAT_TO_DO = ". To rate the vacancy, leave reject out; to reject it, give the key"
                + " of one of the hard rules as criterion and a quote";

        boolean isBlank() {
            return ReplyFields.allBlank(criterion, quote, found);
        }

        /** A rejection filled only in part is never read as a rating: the model is told how to give either. */
        RatingRejection toDomain() {
            try {
                return new RatingRejection(
                        ReplyFields.nonBlank(criterion, "reject.criterion"),
                        ReplyFields.nonBlank(quote, "reject.quote"),
                        found);
            } catch (MalformedReplyException e) {
                throw new MalformedReplyException(e.getMessage() + WHAT_TO_DO);
            }
        }
    }

    record QuoteJson(@Nullable Integer n, @Nullable String quote) {

        MinusQuote toDomain() {
            Integer number = n;
            if (number == null) {
                throw new MalformedReplyException("The field minusQuotes.n is missing");
            }
            return new MinusQuote(number, ReplyFields.nonBlank(quote, "minusQuotes.quote"));
        }
    }

    record FindingJson(@Nullable Integer n, @Nullable String words) {

        Finding toDomain(String field) {
            Integer number = n;
            if (number == null) {
                throw new MalformedReplyException("The field " + field + ".n is missing");
            }
            String given = words;
            if (given == null) {
                throw new MalformedReplyException("The field " + field + ".words is missing");
            }
            return new Finding(number, given);
        }
    }

    private static <T> List<T> orEmpty(@Nullable List<T> list) {
        return list == null ? List.of() : list;
    }
}
