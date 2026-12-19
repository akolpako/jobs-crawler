package io.github.akolpako.jobscrawler.adapter.out.model;

import io.github.akolpako.jobscrawler.application.port.in.evaluation.RatingSubmission;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria;
import io.github.akolpako.jobscrawler.domain.evaluation.Finding;
import io.github.akolpako.jobscrawler.domain.evaluation.MinusQuote;
import io.github.akolpako.jobscrawler.domain.evaluation.RatingRejection;
import io.github.akolpako.jobscrawler.domain.evaluation.RatingVerdict;
import io.github.akolpako.jobscrawler.domain.shared.LanguageCheck;
import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * The input of the tool {@code submit_rating}, in the shape of the input of {@code evaluation_submit_rating} without
 * the batch id. A fault of content goes back to the model to correct: a rating without {@code plus} or {@code minus} or
 * with a filler for its summary, a finding or a quote of a number they do not have, since only these numbers make the
 * score, and a summary clearly in another language than the user's. So does a minus without an entry in
 * {@code minusQuotes}, but its rating is complete without the quote and stands when the model gives no better one; an
 * entry with an empty quote says that the text shows the minus in no words. A fault of form is put right: an empty
 * finding or quote and a second one for a number are left out, for the rest see {@link AnswerWords}.
 */
record RatingAnswer(@Nullable List<JsonNode> ratings) {

    /**
     * @param parts    the ratings item by item; a rating not in shape fails only its own vacancy
     * @param unquoted the ratings that are among the invalid parts only for a minus without an entry in
     *                 {@code minusQuotes}
     */
    record Read(AnswerParts<RatingSubmission> parts, List<RatingSubmission> unquoted) {}

    Read submissions(JsonMapper json, Criteria criteria, MainLanguage language) {
        List<RatingSubmission> unquoted = new ArrayList<>();
        AnswerParts<RatingSubmission> parts = AnswerParts.read(ratings, AnswerParts.Subject.VACANCY, item -> {
            RatingJson rating = json.treeToValue(item, RatingJson.class);
            RatingSubmission submission = rating.toSubmission(criteria, language);
            RatingVerdict verdict = submission.verdict();
            if (verdict == null) {
                return submission;
            }
            List<Integer> missing = rating.withoutQuoteEntry(verdict.minus());
            if (!missing.isEmpty()) {
                criteria.rate(verdict);
                unquoted.add(submission);
                throw new MalformedReplyException("The field minusQuotes has no entry for the numbers " + missing
                        + " of minus. Give the rating again with one entry for every number in minus: a short quote"
                        + " copied character for character from the text, or an empty quote when the text does not show"
                        + " the minus in words. Never make a quote up and never give a loosely related sentence");
            }
            return submission;
        });
        return new Read(parts, List.copyOf(unquoted));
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

        RatingSubmission toSubmission(Criteria criteria, MainLanguage language) {
            String id = ReplyFields.required(vacancyId, "vacancyId");
            RejectJson rejection = reject;
            if (rejection != null && !rejection.isBlank()) {
                return new RatingSubmission(id, rejection.toDomain());
            }
            List<Integer> markedPlus = marked(plus, "plus");
            List<Integer> markedMinus = marked(minus, "minus");
            List<MinusQuote> quotes = quotes();
            List<Finding> pluses = findings(plusFound);
            List<Finding> minuses = findings(minusFound);
            requireNumbered(Stream.of(
                            unnumbered("plusFound", pluses.stream().map(Finding::n), "plus", markedPlus),
                            unnumbered("minusFound", minuses.stream().map(Finding::n), "minus", markedMinus),
                            unnumbered("minusQuotes", quotes.stream().map(MinusQuote::n), "minus", markedMinus))
                    .flatMap(Optional::stream)
                    .toList());
            return new RatingSubmission(
                    id,
                    new RatingVerdict(
                            markedPlus,
                            markedMinus,
                            AnswerWords.marks(id, marks, other, criteria),
                            summaryLine(language),
                            quotes,
                            pluses,
                            minuses));
        }

        private String summaryLine(MainLanguage language) {
            String line = ReplyFields.nonBlank(summary, "summary");
            String name = language.englishName();
            if (RatingVerdict.isFillerSummary(line)) {
                throw new MalformedReplyException("The field summary is a filler, not a summary. A rating needs one"
                        + " line in " + name + " on what the job is and why it fits or not");
            }
            if (LanguageCheck.isClearlyNotIn(line, language)) {
                throw new MalformedReplyException("The summary is not written in " + name
                        + ", the user's language: write it in " + name + "; quotes in it stay as they are");
            }
            return line;
        }

        /** An array left out is not read as an empty one: the model may have named its numbers only elsewhere. */
        private static List<Integer> marked(@Nullable List<Integer> numbers, String field) {
            if (numbers == null) {
                throw new MalformedReplyException(
                        "The field " + field + " is missing. Every rating gives plus and minus:"
                                + " the numbers of the rules that apply, [] when none does; only these numbers make the score");
            }
            return numbers;
        }

        private static Optional<String> unnumbered(
                String field, Stream<Integer> named, String side, List<Integer> marked) {
            List<Integer> missing =
                    named.filter(n -> !marked.contains(n)).sorted().toList();
            return missing.isEmpty()
                    ? Optional.empty()
                    : Optional.of(field + " names the numbers " + missing + ", which are not in " + side);
        }

        private static void requireNumbered(List<String> faults) {
            if (!faults.isEmpty()) {
                throw new MalformedReplyException(String.join("; ", faults)
                        + ". Only the numbers in plus and minus make the score: add the numbers of the rules that apply"
                        + " to plus or minus, and leave out the entries of the others");
            }
        }

        /** The numbers of minus the model decided nothing about; an empty quote is a decision. */
        private List<Integer> withoutQuoteEntry(List<Integer> markedMinus) {
            Set<Integer> decided = new HashSet<>();
            for (QuoteJson given : orEmpty(minusQuotes)) {
                if (given.n() != null && given.quote() != null) {
                    decided.add(given.n());
                }
            }
            return markedMinus.stream()
                    .filter(n -> !decided.contains(n))
                    .distinct()
                    .sorted()
                    .toList();
        }

        private List<MinusQuote> quotes() {
            Map<Integer, MinusQuote> byMinus = new LinkedHashMap<>();
            for (QuoteJson given : orEmpty(minusQuotes)) {
                Integer n = given.n();
                String quote = given.quote();
                if (n != null && quote != null && !quote.isBlank()) {
                    byMinus.putIfAbsent(n, new MinusQuote(n, quote));
                }
            }
            return List.copyOf(byMinus.values());
        }

        private static List<Finding> findings(@Nullable List<FindingJson> all) {
            Map<Integer, Finding> byNumber = new LinkedHashMap<>();
            for (FindingJson given : orEmpty(all)) {
                Integer n = given.n();
                String words = AnswerWords.found(given.words());
                if (n != null && words != null) {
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
