package io.github.akolpako.jobscrawler.adapter.out.model;

import io.github.akolpako.jobscrawler.application.port.in.evaluation.RatingSubmission;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria;
import io.github.akolpako.jobscrawler.domain.evaluation.Finding;
import io.github.akolpako.jobscrawler.domain.evaluation.MinusQuote;
import io.github.akolpako.jobscrawler.domain.evaluation.RatingRejection;
import io.github.akolpako.jobscrawler.domain.evaluation.RatingVerdict;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * The input of the tool {@code submit_rating}, in the shape of the input of {@code evaluation_submit_rating} without
 * the batch id. A fault of content goes back to the model to correct; one of form is put right: a finding or a quote of
 * a number the rating does not mark, a second one for a number and an empty one are left out, for the rest see
 * {@link AnswerWords}.
 */
record RatingAnswer(@Nullable List<JsonNode> ratings) {

    /** The ratings item by item; a rating not in shape fails only its own vacancy. */
    AnswerParts<RatingSubmission> submissions(JsonMapper json, Criteria criteria) {
        return AnswerParts.read(
                ratings,
                AnswerParts.Subject.VACANCY,
                item -> json.treeToValue(item, RatingJson.class).toSubmission(criteria));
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

        RatingSubmission toSubmission(Criteria criteria) {
            String id = ReplyFields.required(vacancyId, "vacancyId");
            RejectJson rejection = reject;
            if (rejection != null && !rejection.isBlank()) {
                return new RatingSubmission(id, rejection.toDomain());
            }
            return new RatingSubmission(
                    id,
                    new RatingVerdict(
                            orEmpty(plus),
                            orEmpty(minus),
                            AnswerWords.marks(id, marks, other, criteria),
                            ReplyFields.nonBlank(summary, "summary"),
                            quotes(),
                            findings(plusFound, orEmpty(plus)),
                            findings(minusFound, orEmpty(minus))));
        }

        private List<MinusQuote> quotes() {
            Map<Integer, MinusQuote> byMinus = new LinkedHashMap<>();
            for (QuoteJson given : orEmpty(minusQuotes)) {
                Integer n = given.n();
                String quote = given.quote();
                if (n != null
                        && quote != null
                        && !quote.isBlank()
                        && orEmpty(minus).contains(n)) {
                    byMinus.putIfAbsent(n, new MinusQuote(n, quote));
                }
            }
            return List.copyOf(byMinus.values());
        }

        private static List<Finding> findings(@Nullable List<FindingJson> all, List<Integer> marked) {
            Map<Integer, Finding> byNumber = new LinkedHashMap<>();
            for (FindingJson given : orEmpty(all)) {
                Integer n = given.n();
                String words = AnswerWords.found(given.words());
                if (n != null && words != null && marked.contains(n)) {
                    byNumber.putIfAbsent(n, new Finding(n, words));
                }
            }
            return List.copyOf(byNumber.values());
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
                        AnswerWords.found(found));
            } catch (MalformedReplyException e) {
                throw new MalformedReplyException(e.getMessage() + WHAT_TO_DO);
            }
        }
    }

    record QuoteJson(@Nullable Integer n, @Nullable String quote) {}

    record FindingJson(@Nullable Integer n, @Nullable String words) {}

    private static <T> List<T> orEmpty(@Nullable List<T> list) {
        return list == null ? List.of() : list;
    }
}
