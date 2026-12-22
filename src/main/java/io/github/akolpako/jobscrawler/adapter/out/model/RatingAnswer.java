package io.github.akolpako.jobscrawler.adapter.out.model;

import io.github.akolpako.jobscrawler.application.port.in.evaluation.RatingSubmission;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.RatingReply;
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
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * The input of the tool {@code submit_rating}, in the shape of the input of {@code evaluation_submit_rating} without
 * the batch id. The field {@code verdict} alone says whether a vacancy is rated or rejected; an answer without it, or
 * one whose {@code reject} contradicts it, is neither, however its summary reads. A fault of content goes back to the
 * model to correct: such a verdict, a rating without {@code plus} or {@code minus} or
 * with a filler for its summary, a finding or a quote of a number they do not have, since only these numbers make the
 * score, and a summary clearly in another language than the user's. So does a minus without an entry in
 * {@code minusQuotes}, but its rating is complete without the quote and stands when the model gives no better one; an
 * entry with an empty quote says that the text shows the minus in no words. A rating with entries of numbers it does
 * not mark is also given without them, to be taken when the model can be asked no more. A rating with several faults
 * is refused with all of them, the verdict first, so that one correction can mend them all. A fault of form is put right:
 * an empty finding or quote and a second one for a number are left out, for the rest see {@link AnswerWords}.
 */
record RatingAnswer(@Nullable List<JsonNode> ratings) {

    /**
     * @param parts    the ratings item by item; a rating not in shape fails only its own vacancy
     * @param unquoted the ratings that are among the invalid parts only for a minus without an entry in
     *                 {@code minusQuotes}
     * @param trimmed  the ratings refused for entries of numbers they do not mark, without those entries
     */
    record Read(
            AnswerParts<RatingSubmission> parts, List<RatingSubmission> unquoted, List<RatingReply.Trimmed> trimmed) {}

    Read submissions(JsonMapper json, Criteria criteria, MainLanguage language) {
        List<RatingSubmission> unquoted = new ArrayList<>();
        List<RatingReply.Trimmed> trimmed = new ArrayList<>();
        AnswerParts<RatingSubmission> parts = AnswerParts.read(ratings, AnswerParts.Subject.VACANCY, item -> {
            RatingJson rating = json.treeToValue(item, RatingJson.class);
            List<String> faults = rating.faults(language);
            List<Unmarked> unmarked = rating.unmarked();
            if (!unmarked.isEmpty()) {
                rating.trimmed(criteria, language, unmarked).ifPresent(trimmed::add);
                faults.add(unmarkedFault(unmarked));
            }
            List<Integer> withoutQuote = rating.withoutQuoteEntry();
            if (!faults.isEmpty() && !withoutQuote.isEmpty()) {
                faults.add(quoteFault(withoutQuote));
            }
            if (!faults.isEmpty()) {
                throw refusal(faults);
            }
            RatingSubmission submission = rating.toSubmission(criteria, language);
            RatingVerdict verdict = submission.verdict();
            if (verdict == null) {
                return submission;
            }
            if (!withoutQuote.isEmpty()) {
                criteria.rate(verdict);
                unquoted.add(submission);
                throw new MalformedReplyException(quoteFault(withoutQuote));
            }
            return submission;
        });
        return new Read(parts, List.copyOf(unquoted), List.copyOf(trimmed));
    }

    /** The entries of one field whose numbers are not on their side, plus or minus. */
    private record Unmarked(String field, List<Integer> numbers, String side) {

        static Optional<Unmarked> of(String field, Stream<Integer> named, String side, List<Integer> marked) {
            List<Integer> missing =
                    named.filter(n -> !marked.contains(n)).sorted().toList();
            return missing.isEmpty() ? Optional.empty() : Optional.of(new Unmarked(field, missing, side));
        }
    }

    /** Every fault of a rating at once, so that a correction does not mend one and leave the next for later. */
    private static MalformedReplyException refusal(List<String> faults) {
        if (faults.size() == 1) {
            return new MalformedReplyException(faults.getFirst());
        }
        StringBuilder text =
                new StringBuilder("The rating has " + faults.size() + " faults; correct all of them in one answer:");
        for (int i = 0; i < faults.size(); i++) {
            text.append(i == 0 ? " (" : "; (").append(i + 1).append(") ").append(faults.get(i));
        }
        return new MalformedReplyException(text.toString());
    }

    private static String quoteFault(List<Integer> missing) {
        return "The field minusQuotes has no entry for the numbers " + missing
                + " of minus. Give the rating again with one entry for every number in minus: a short quote"
                + " copied character for character from the text, or an empty quote when the text does not show"
                + " the minus in words. Never make a quote up and never give a loosely related sentence";
    }

    private static String unmarkedFault(List<Unmarked> unmarked) {
        String faults = unmarked.stream()
                .map(entries -> entries.field() + " names the numbers " + entries.numbers() + ", which are not in "
                        + entries.side())
                .collect(Collectors.joining("; "));
        return faults
                + ". A number goes into plus or minus first; plusFound, minusFound and minusQuotes only add to it."
                + " If the rule of a number applies, put the number into plus or minus; if it does not, remove the"
                + " entry";
    }

    record RatingJson(
            @Nullable String vacancyId,
            @Nullable String verdict,
            @Nullable List<Integer> plus,
            @Nullable List<Integer> minus,
            @Nullable List<String> marks,
            @Nullable String other,
            @Nullable String summary,
            @Nullable RejectJson reject,
            @Nullable List<QuoteJson> minusQuotes,
            @Nullable List<FindingJson> plusFound,
            @Nullable List<FindingJson> minusFound) {

        private static final String RATE = "rate";
        private static final String REJECT = "reject";

        RatingSubmission toSubmission(Criteria criteria, MainLanguage language) {
            String id = ReplyFields.required(vacancyId, "vacancyId");
            Optional<String> verdictFault = verdictFault();
            if (verdictFault.isPresent()) {
                throw new MalformedReplyException(verdictFault.get());
            }
            RejectJson rejection = filledReject();
            if (rejection != null) {
                return new RatingSubmission(id, rejection.toDomain());
            }
            List<Integer> markedPlus = marked(plus, "plus");
            List<Integer> markedMinus = marked(minus, "minus");
            return new RatingSubmission(
                    id,
                    new RatingVerdict(
                            markedPlus,
                            markedMinus,
                            AnswerWords.marks(id, marks, other, criteria),
                            summaryLine(language),
                            quotes(),
                            findings(plusFound),
                            findings(minusFound)));
        }

        /**
         * The faults of the verdict and of the fields that go with it: {@code reject} for a rejection, for a rating
         * the fields every rating gives, the summary first, since its words are what the user reads.
         */
        List<String> faults(MainLanguage language) {
            List<String> faults = new ArrayList<>();
            verdictFault().ifPresent(faults::add);
            if (!meansRating()) {
                RejectJson rejection = filledReject();
                if (rejection != null) {
                    faultOf(rejection::toDomain).ifPresent(faults::add);
                }
                return faults;
            }
            faultOf(() -> summaryLine(language)).ifPresent(faults::add);
            if (plus == null && minus == null) {
                faults.add(numbersMissing("fields plus and minus are"));
                return faults;
            }
            faultOf(() -> marked(plus, "plus")).ifPresent(faults::add);
            faultOf(() -> marked(minus, "minus")).ifPresent(faults::add);
            return faults;
        }

        private Optional<String> verdictFault() {
            boolean rejectFilled = filledReject() != null;
            String given = verdict == null || verdict.isBlank() ? null : verdict;
            String fault = switch (given) {
                case null -> "The field verdict is missing";
                case RATE -> rejectFilled ? "The verdict is rate, but reject is filled" : null;
                case REJECT -> rejectFilled ? null : "The verdict is reject, but reject is missing or blank";
                default -> "The verdict " + given + " is unknown";
            };
            return Optional.ofNullable(fault).map(text -> text + ". " + RejectJson.WHAT_TO_DO);
        }

        /** Whether the fields of a rating are to be checked: without a usable verdict, unless reject is filled. */
        private boolean meansRating() {
            return RATE.equals(verdict) || !REJECT.equals(verdict) && filledReject() == null;
        }

        /** {@code null} when the model left it out or sent it with nothing but blank fields. */
        private @Nullable RejectJson filledReject() {
            RejectJson rejection = reject;
            return rejection == null || rejection.isBlank() ? null : rejection;
        }

        private static Optional<String> faultOf(Runnable check) {
            try {
                check.run();
                return Optional.empty();
            } catch (MalformedReplyException e) {
                return Optional.of(String.valueOf(e.getMessage()));
            }
        }

        /**
         * The entries of numbers this rating does not mark; empty for a rejection and for a rating without plus or
         * minus, which has a fault of its own.
         */
        List<Unmarked> unmarked() {
            List<Integer> markedPlus = plus;
            List<Integer> markedMinus = minus;
            if (!meansRating() || markedPlus == null || markedMinus == null) {
                return List.of();
            }
            return Stream.of(
                            Unmarked.of(
                                    "plusFound", findings(plusFound).stream().map(Finding::n), "plus", markedPlus),
                            Unmarked.of(
                                    "minusFound", findings(minusFound).stream().map(Finding::n), "minus", markedMinus),
                            Unmarked.of("minusQuotes", quotes().stream().map(MinusQuote::n), "minus", markedMinus))
                    .flatMap(Optional::stream)
                    .toList();
        }

        /** This rating without the entries of unmarked numbers; empty when it has another fault too. */
        Optional<RatingReply.Trimmed> trimmed(Criteria criteria, MainLanguage language, List<Unmarked> unmarked) {
            List<Integer> markedPlus = orEmpty(plus);
            List<Integer> markedMinus = orEmpty(minus);
            RatingJson marked = new RatingJson(
                    vacancyId,
                    verdict,
                    plus,
                    minus,
                    marks,
                    other,
                    summary,
                    reject,
                    onlyOf(minusQuotes, QuoteJson::n, markedMinus),
                    onlyOf(plusFound, FindingJson::n, markedPlus),
                    onlyOf(minusFound, FindingJson::n, markedMinus));
            String dropped = unmarked.stream()
                    .map(entries -> entries.field() + " " + entries.numbers())
                    .collect(Collectors.joining(", "));
            try {
                return Optional.of(new RatingReply.Trimmed(marked.toSubmission(criteria, language), dropped));
            } catch (MalformedReplyException e) {
                return Optional.empty();
            }
        }

        private static <T> List<T> onlyOf(
                @Nullable List<T> entries, Function<T, @Nullable Integer> number, List<Integer> marked) {
            return orEmpty(entries).stream()
                    .filter(entry -> {
                        Integer n = number.apply(entry);
                        return n != null && marked.contains(n);
                    })
                    .toList();
        }

        private String summaryLine(MainLanguage language) {
            String name = language.englishName();
            String given = summary;
            if (given == null || given.isBlank()) {
                throw new MalformedReplyException("The field summary is " + (given == null ? "missing" : "empty")
                        + ". A rating needs one line in " + name + " on what the job is and why it fits or not");
            }
            String line = given;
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
                throw new MalformedReplyException(numbersMissing("field " + field + " is"));
            }
            return numbers;
        }

        private static String numbersMissing(String fields) {
            return "The " + fields + " missing. Every rating gives plus and minus: the numbers of the rules that apply,"
                    + " [] when none does; only these numbers make the score";
        }

        /** The numbers of minus of a rating the model decided nothing about; an empty quote is a decision. */
        List<Integer> withoutQuoteEntry() {
            if (!meansRating()) {
                return List.of();
            }
            Set<Integer> decided = new HashSet<>();
            for (QuoteJson given : orEmpty(minusQuotes)) {
                if (given.n() != null && given.quote() != null) {
                    decided.add(given.n());
                }
            }
            return orEmpty(minus).stream()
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

        private static final String WHAT_TO_DO =
                "To reject the vacancy, send verdict \"reject\" with a complete reject:"
                        + " the key of the hard rule that fails as criterion and a quote copied from the vacancy, with plus and"
                        + " minus [] and an empty summary. To rate it, send verdict \"rate\" with reject null, with plus, minus"
                        + " and a summary. The summary never tells a rejection";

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
                throw new MalformedReplyException(e.getMessage() + ". " + WHAT_TO_DO);
            }
        }
    }

    record QuoteJson(@Nullable Integer n, @Nullable String quote) {}

    record FindingJson(@Nullable Integer n, @Nullable String words) {}

    private static <T> List<T> orEmpty(@Nullable List<T> list) {
        return list == null ? List.of() : list;
    }
}
