package io.github.akolpako.jobscrawler.domain.cv.advice;

import io.github.akolpako.jobscrawler.domain.evaluation.Quotes;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The checks the server makes of recommendations on the CV, the same for its own model and for the agent: quotes are
 * in the CV or the vacancy, and a number the advice states is in one of them. Experience the CV does not show is
 * asked about ({@link FitKind#ADD_IF_TRUE}), never claimed. A problem names its item by its number from 1 and never
 * quotes the CV.
 */
public final class AdviceChecks {

    public static final int MAX_REVIEW_RECOMMENDATIONS = 12;
    public static final int MAX_FIT_RECOMMENDATIONS = 10;
    public static final int MAX_KEYWORDS = 30;
    public static final int MAX_QUOTE = 200;
    public static final int MAX_PROBLEM = 300;
    public static final int MAX_SUGGESTION = 500;
    public static final int MAX_TERM = 40;
    public static final int MAX_ALSO_AS = 5;

    private static final Pattern NUMBER = Pattern.compile("\\d(?:[\\d'’,.]*\\d)?");
    private static final Pattern UNIT_AFTER = Pattern.compile("^\\s?(?:%|[kKM]\\b|CHF|EUR|USD|€|\\$)");
    private static final Pattern UNIT_BEFORE = Pattern.compile("(?:CHF|EUR|USD|€|\\$)\\s?$");
    private static final int MIN_DIGITS = 3;
    private static final int FIRST_YEAR = 1950;
    private static final int LAST_YEAR = 2099;
    private static final int YEAR_DIGITS = 4;
    private static final int CONTEXT = 4;

    private AdviceChecks() {}

    /**
     * What is wrong with one item of an answer.
     *
     * @param index of the item in its list, from 0
     * @param item  the item as the model and the journal name it: {@code recommendation 3}
     */
    public record Problem(int index, String item, String reason) {

        public Problem {
            Objects.requireNonNull(item, "item");
            Objects.requireNonNull(reason, "reason");
        }

        /** The line handed back to the model or the agent to correct. */
        public String correction() {
            return item + ": " + reason;
        }

        /** The line of the run's errors once the item is dropped. */
        public String dropped() {
            return item + " dropped: " + reason;
        }
    }

    public static List<Problem> ofReview(List<CvRecommendation> recommendations, String cvText) {
        List<Problem> problems = new ArrayList<>();
        Set<String> known = numbersIn(cvText);
        for (int i = 0; i < recommendations.size(); i++) {
            CvRecommendation recommendation = recommendations.get(i);
            int index = i;
            String item = "recommendation " + (i + 1);
            if (i >= MAX_REVIEW_RECOMMENDATIONS) {
                problems.add(new Problem(i, item, "more than " + MAX_REVIEW_RECOMMENDATIONS + " recommendations"));
                continue;
            }
            reasonOfReview(recommendation, cvText, known)
                    .ifPresent(reason -> problems.add(new Problem(index, item, reason)));
        }
        return problems;
    }

    private static Optional<String> reasonOfReview(CvRecommendation recommendation, String cvText, Set<String> known) {
        String quote = recommendation.cvQuote();
        if (quote.length() > MAX_QUOTE) {
            return Optional.of("the CV quote is longer than " + MAX_QUOTE + " characters");
        }
        if (!quote.isBlank() && !Quotes.foundIn(quote, cvText)) {
            return Optional.of("the CV quote is not in the CV");
        }
        if (recommendation.problem().isBlank() || recommendation.problem().length() > MAX_PROBLEM) {
            return Optional.of("the problem is blank or longer than " + MAX_PROBLEM + " characters");
        }
        return reasonOfSuggestion(recommendation.suggestion(), known, "the CV");
    }

    public static List<Problem> ofFit(
            List<FitKeyword> keywords, List<FitRecommendation> recommendations, String cvText, String vacancyText) {
        List<Problem> problems = new ArrayList<>();
        for (int i = 0; i < keywords.size(); i++) {
            int index = i;
            String item = "keyword " + (i + 1);
            if (i >= MAX_KEYWORDS) {
                problems.add(new Problem(i, item, "more than " + MAX_KEYWORDS + " keywords"));
                continue;
            }
            reasonOfKeyword(keywords.get(i), vacancyText)
                    .ifPresent(reason -> problems.add(new Problem(index, item, reason)));
        }
        Set<String> known = numbersIn(cvText + "\n" + vacancyText);
        for (int i = 0; i < recommendations.size(); i++) {
            int index = i;
            String item = "recommendation " + (i + 1);
            if (i >= MAX_FIT_RECOMMENDATIONS) {
                problems.add(new Problem(i, item, "more than " + MAX_FIT_RECOMMENDATIONS + " recommendations"));
                continue;
            }
            reasonOfFit(recommendations.get(i), cvText, vacancyText, known)
                    .ifPresent(reason -> problems.add(new Problem(index, item, reason)));
        }
        return problems;
    }

    private static Optional<String> reasonOfKeyword(FitKeyword keyword, String vacancyText) {
        if (keyword.term().isBlank() || keyword.term().length() > MAX_TERM) {
            return Optional.of("the term is blank or longer than " + MAX_TERM + " characters");
        }
        if (keyword.alsoAs().size() > MAX_ALSO_AS) {
            return Optional.of("more than " + MAX_ALSO_AS + " other spellings");
        }
        return reasonOfVacancyQuote(keyword.vacancyQuote(), vacancyText);
    }

    private static Optional<String> reasonOfFit(
            FitRecommendation recommendation, String cvText, String vacancyText, Set<String> known) {
        Optional<String> vacancyQuote = reasonOfVacancyQuote(recommendation.vacancyQuote(), vacancyText);
        if (vacancyQuote.isPresent()) {
            return vacancyQuote;
        }
        String quote = recommendation.cvQuote();
        boolean asks = recommendation.kind() == FitKind.ADD_IF_TRUE;
        if (asks && !quote.isBlank()) {
            return Optional.of("add_if_true quotes no line of the CV: the CV does not show it");
        }
        if (!asks && quote.isBlank()) {
            return Optional.of("the CV quote is missing; only add_if_true goes without one");
        }
        if (quote.length() > MAX_QUOTE) {
            return Optional.of("the CV quote is longer than " + MAX_QUOTE + " characters");
        }
        if (!asks && !Quotes.foundIn(quote, cvText)) {
            return Optional.of("the CV quote is not in the CV");
        }
        return reasonOfSuggestion(recommendation.suggestion(), known, "the CV or the vacancy");
    }

    private static Optional<String> reasonOfVacancyQuote(String quote, String vacancyText) {
        if (quote.isBlank() || quote.length() > MAX_QUOTE) {
            return Optional.of("the vacancy quote is blank or longer than " + MAX_QUOTE + " characters");
        }
        if (!Quotes.foundIn(quote, vacancyText)) {
            return Optional.of("the vacancy quote is not in the vacancy");
        }
        return Optional.empty();
    }

    private static Optional<String> reasonOfSuggestion(String suggestion, Set<String> known, String where) {
        if (suggestion.isBlank() || suggestion.length() > MAX_SUGGESTION) {
            return Optional.of("the suggestion is blank or longer than " + MAX_SUGGESTION + " characters");
        }
        return claimedNumbers(suggestion).stream()
                .filter(number -> !known.contains(number))
                .findFirst()
                .map(number -> "the suggestion states the number " + number + ", which is not in " + where);
    }

    /**
     * The numbers a text states as facts: with a percent sign, {@code k} or {@code M}, a currency, or of three digits
     * or more but a year; each as its digits only.
     */
    static List<String> claimedNumbers(String text) {
        List<String> claims = new ArrayList<>();
        Matcher numbers = NUMBER.matcher(text);
        while (numbers.find()) {
            String digits = digitsOf(numbers.group());
            String before = text.substring(Math.max(0, numbers.start() - CONTEXT), numbers.start());
            String after = text.substring(numbers.end(), Math.min(text.length(), numbers.end() + CONTEXT));
            boolean unit = UNIT_AFTER.matcher(after).find()
                    || UNIT_BEFORE.matcher(before).find();
            if (unit || (digits.length() >= MIN_DIGITS && !isYear(digits))) {
                claims.add(digits);
            }
        }
        return claims;
    }

    private static Set<String> numbersIn(String text) {
        Set<String> found = new HashSet<>();
        Matcher numbers = NUMBER.matcher(text);
        while (numbers.find()) {
            found.add(digitsOf(numbers.group()));
        }
        return found;
    }

    private static boolean isYear(String digits) {
        if (digits.length() != YEAR_DIGITS) {
            return false;
        }
        int value = Integer.parseInt(digits);
        return value >= FIRST_YEAR && value <= LAST_YEAR;
    }

    private static String digitsOf(String number) {
        return number.replaceAll("\\D", "");
    }
}
