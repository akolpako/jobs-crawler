package io.github.akolpako.jobscrawler.adapter.in.mcp.evaluation;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpRefusal;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.RatingSubmission;
import io.github.akolpako.jobscrawler.domain.evaluation.EvaluationRefusal;
import io.github.akolpako.jobscrawler.domain.evaluation.Finding;
import io.github.akolpako.jobscrawler.domain.evaluation.RatingVerdict;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import io.github.akolpako.jobscrawler.domain.shared.Message;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;

/**
 * @param verdict {@code rate} or {@code reject}. The schema does not require it, so that a call without it, as an older
 *                agent sends it, gets a refusal that says what to add instead of a bare validation error
 * @param plus    numbers of the pluses the text shows
 * @param minus   numbers of the minuses the text shows
 * @param marks   keys of hard rules the text leaves unclear about
 * @param other   the agent's words for an unclear point no hard rule fits
 * @param summary one line: what the job is and why it fits or not; {@code null} with {@code reject}
 * @param reject  the hard rule the vacancy fails after all; {@code null} for a rating
 * @param minusQuotes the sentences of the text that show the minuses, an empty one for a minus the text does not show
 *                    in words; {@code null} when none is quoted
 * @param plusFound   what the text shows for the pluses; {@code null} when none is given
 * @param minusFound  what the text shows for the minuses; {@code null} when none is given
 */
record RatingInput(
        @JsonPropertyDescription("A vacancy of the batch") String vacancyId,

        @JsonPropertyDescription(
                "Always required, decide it first. reject: the vacancy plainly fails a hard rule; it is "
                        + "filtered out, and reject names the rule and the quote. rate: every other vacancy, also one with "
                        + "nothing to mark; reject is left out")
        @Nullable
        String verdict,

        @JsonPropertyDescription("Numbers of the pluses the text shows; required for a rating, [] when it shows none. "
                + "Only the numbers in plus and minus make the score")
        @Nullable
        List<Integer> plus,

        @JsonPropertyDescription("Numbers of the minuses the text shows; required for a rating, [] when it shows none. "
                + "Only the numbers in plus and minus make the score")
        @Nullable
        List<Integer> minus,

        @JsonPropertyDescription("Keys of hard rules whose unclear fits the vacancy") @Nullable
        List<String> marks,

        @JsonPropertyDescription("Only when the text leaves something unclear that no hard rule covers: what, in "
                + "your own words, at most 30 characters")
        @Nullable
        String other,

        @JsonPropertyDescription(
                "One line in the user's language (the batch's language field), not in that of the vacancy: what the job "
                        + "is and why it fits or not; required with verdict rate, left out with verdict "
                        + "reject: a rejection is told only in reject")
        @Nullable
        String summary,

        @JsonPropertyDescription("Required with verdict reject: the hard rule that fails and the quote that shows it. "
                + "Left out with verdict rate")
        @Nullable
        RejectInput reject,

        @JsonPropertyDescription("One entry for every number in minus: the number and one short sentence of the "
                + "text that shows the minus, character for character. The quote is empty for a minus the text shows "
                + "only by what it leaves out and for one of a company's red flag; never a made-up or loosely "
                + "related sentence. A quote marks no minus: its number stands in minus too")
        @Nullable
        List<MinusQuoteInput> minusQuotes,

        @JsonPropertyDescription(
                "Up to three words in the user's language, at most 30 characters, naming what the text "
                        + "shows for a plus in plus, e.g. Senior with ownership; product and tech names as written. "
                        + "One per number. The words mark no plus: the number stands in plus too")
        @Nullable
        List<PlusFoundInput> plusFound,

        @JsonPropertyDescription(
                "Up to three words in the user's language, at most 30 characters, naming what the text "
                        + "shows for a minus in minus, e.g. Client site in Bern; product and tech names as written. "
                        + "One per number. The words mark no minus: the number stands in minus too")
        @Nullable
        List<MinusFoundInput> minusFound) {

    private static final String RATE = "rate";
    private static final String REJECT = "reject";

    RatingSubmission toSubmission() {
        String id = Objects.requireNonNull(vacancyId, "vacancyId");
        Optional<Message> verdictFault = verdictFault();
        RejectInput rejection = filledReject();
        if (rejection != null && verdictFault.isEmpty()) {
            return new RatingSubmission(id, rejection.toDomain(id));
        }
        List<Message> faults = new ArrayList<>();
        verdictFault.ifPresent(faults::add);
        if (meansRating()) {
            addRatingFaults(faults);
        }
        if (faults.size() == 1) {
            throw new InvalidValueException(McpRefusal.RATING_FAULT.with(id, faults.getFirst()));
        }
        if (!faults.isEmpty()) {
            throw new InvalidValueException(McpRefusal.RATING_FAULTS.with(id, faults.size(), listed(faults)));
        }
        List<Integer> givenPlus = Objects.requireNonNull(plus, "plus");
        List<Integer> givenMinus = Objects.requireNonNull(minus, "minus");
        String line = Objects.requireNonNull(summary, "summary");
        List<MinusQuoteInput> givenQuotes = minusQuotes;
        return new RatingSubmission(
                id,
                new RatingVerdict(
                        givenPlus,
                        givenMinus,
                        AgentMarks.of(marks, other),
                        line,
                        givenQuotes == null
                                ? List.of()
                                : givenQuotes.stream()
                                        .filter(given -> !given.isEmpty())
                                        .map(MinusQuoteInput::toDomain)
                                        .toList(),
                        findings(plusFound, PlusFoundInput::toDomain),
                        findings(minusFound, MinusFoundInput::toDomain)));
    }

    private Optional<Message> verdictFault() {
        boolean rejectFilled = filledReject() != null;
        String given = verdict == null || verdict.isBlank() ? null : verdict;
        Message whatToSend = McpRefusal.VERDICT_WHAT_TO_SEND.with();
        return Optional.ofNullable(
                switch (given) {
                    case null -> McpRefusal.VERDICT_MISSING.with(whatToSend);
                    case RATE -> rejectFilled ? McpRefusal.VERDICT_RATE_WITH_REJECT.with(whatToSend) : null;
                    case REJECT -> rejectFilled ? null : McpRefusal.VERDICT_REJECT_WITHOUT_REJECT.with(whatToSend);
                    default -> McpRefusal.VERDICT_UNKNOWN.with(given, whatToSend);
                });
    }

    /** Whether the fields of a rating are to be checked: without a usable verdict, unless reject is filled. */
    private boolean meansRating() {
        return RATE.equals(verdict) || !REJECT.equals(verdict) && filledReject() == null;
    }

    /** {@code null} when it was left out or sent with nothing but blank fields. */
    private @Nullable RejectInput filledReject() {
        RejectInput rejection = reject;
        return rejection == null || rejection.isBlank() ? null : rejection;
    }

    /**
     * Adds every reason the rating cannot be taken, the summary first, so that one correction can mend them all. Entries
     * of numbers the rating does not mark are named here only beside another reason: alone they are refused when the
     * rating is checked against the criteria.
     */
    private void addRatingFaults(List<Message> faults) {
        String line = summary;
        if (line == null || line.isBlank()) {
            faults.add(McpRefusal.SUMMARY_NEEDED.with());
        } else if (RatingVerdict.isFillerSummary(line)) {
            faults.add(McpRefusal.SUMMARY_FILLER.with());
        }
        List<Integer> givenPlus = plus;
        List<Integer> givenMinus = minus;
        if (givenPlus == null || givenMinus == null) {
            faults.add(McpRefusal.PLUS_AND_MINUS_NEEDED.with());
            return;
        }
        if (faults.isEmpty()) {
            return;
        }
        unmarked(plusFound, PlusFoundInput::n, givenPlus, EvaluationRefusal.FOUND_OF_UNMARKED_PLUS, faults);
        unmarked(minusFound, MinusFoundInput::n, givenMinus, EvaluationRefusal.FOUND_OF_UNMARKED_MINUS, faults);
        List<MinusQuoteInput> quoted = minusQuotes == null
                ? List.of()
                : minusQuotes.stream().filter(given -> !given.isEmpty()).toList();
        unmarked(quoted, MinusQuoteInput::n, givenMinus, EvaluationRefusal.QUOTE_OF_UNMARKED_MINUS, faults);
    }

    private static <T> void unmarked(
            @Nullable List<T> given,
            Function<T, @Nullable Integer> number,
            List<Integer> marked,
            EvaluationRefusal refusal,
            List<Message> faults) {
        if (given == null) {
            return;
        }
        given.stream()
                .map(number)
                .filter(Objects::nonNull)
                .filter(n -> !marked.contains(n))
                .forEach(n -> faults.add(refusal.with(n)));
    }

    /** The faults as one list, numbered from 1. */
    private static Message listed(List<Message> faults) {
        Message listed = McpRefusal.NUMBERED_FAULT.with(1, faults.getFirst());
        for (int i = 1; i < faults.size(); i++) {
            listed = McpRefusal.FAULT_LIST.with(listed, McpRefusal.NUMBERED_FAULT.with(i + 1, faults.get(i)));
        }
        return listed;
    }

    private static <T> List<Finding> findings(@Nullable List<T> given, Function<T, Finding> toDomain) {
        return given == null ? List.of() : given.stream().map(toDomain).toList();
    }
}
