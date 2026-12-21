package io.github.akolpako.jobscrawler.domain.evaluation;

import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import io.github.akolpako.jobscrawler.domain.shared.Texts;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

/**
 * The rules the agent evaluates vacancies by. Versions are kept by {@link CriteriaVersion}.
 *
 * @param hardRules the hard rules: a vacancy that fails one is filtered out, one the text leaves unclear about
 *                  passes with a mark; when no rule fits an unclear point, the agent marks the built-in
 *                  {@value #OTHER} in its own words. A mark is for the user and does not change the score
 * @param plus      for the rating, numbered
 * @param minus     for the rating, numbered
 * @param notes     free text for the agent; empty when there is none
 */
public record Criteria(List<HardRule> hardRules, List<Rule> plus, List<Rule> minus, String notes) {

    /** The key of the built-in mark the agent sets, in its own words, when no hard rule fits an unclear point. */
    public static final String OTHER = RejectReason.OTHER;

    /**
     * The longest text the agent may give an {@value #OTHER} mark: it is shown as a badge. Marks stored under the
     * earlier limit of 60 keep their longer text.
     */
    public static final int OTHER_MAX_LENGTH = 30;

    /** The longest text of an {@value #OTHER} mark that is stored: the earlier limit, which the badge still shows well. */
    public static final int OTHER_ACCEPTED_LENGTH = 60;

    public Criteria {
        hardRules = List.copyOf(hardRules);
        plus = List.copyOf(plus);
        minus = List.copyOf(minus);
        Objects.requireNonNull(notes, "notes");
        requireUnique(hardRules, HardRule::key, EvaluationRefusal.DUPLICATE_HARD_RULE);
        requireUnique(plus, Rule::n, EvaluationRefusal.DUPLICATE_PLUS);
        requireUnique(minus, Rule::n, EvaluationRefusal.DUPLICATE_MINUS);
        for (Rule rule : plus) {
            if (rule.weight() < 0) {
                throw new InvalidValueException(EvaluationRefusal.NEGATIVE_PLUS.with(rule.n(), rule.weight()));
            }
        }
        for (Rule rule : minus) {
            if (rule.weight() > 0) {
                throw new InvalidValueException(EvaluationRefusal.POSITIVE_MINUS.with(rule.n(), rule.weight()));
            }
        }
        if (plus.stream().allMatch(rule -> rule.weight() == 0) && minus.stream().allMatch(rule -> rule.weight() == 0)) {
            throw new InvalidValueException(EvaluationRefusal.NO_WEIGHT.with());
        }
    }

    /**
     * Turns the agent's verdict into a rating: keeps its pluses and minuses and scores the sum of their weights
     * ({@link #score}). Marks give no minus. Without a text to check quotes against, see
     * {@link #rate(RatingVerdict, String)}.
     *
     * @throws InvalidValueException when the verdict names a plus, minus or mark the criteria do not have
     */
    public Rating rate(RatingVerdict verdict) {
        return rate(verdict, null);
    }

    /**
     * Turns the agent's verdict into a rating as {@link #rate(RatingVerdict)} does and checks the quotes of its minuses
     * against the vacancy text, normalised as the filter's quote is ({@link Quotes}): a quote the text has is
     * kept to be marked, one it does not have is kept apart as missed; neither refuses the rating.
     *
     * @param text the vacancy text; {@code null} when the vacancy has none, then every quote is missed
     * @throws InvalidValueException when the verdict names a plus, minus or mark the criteria do not have, quotes
     *                                  a minus it does not mark or one minus twice, gives a finding of a plus or minus
     *                                  it does not mark, two of one, or one over {@value Finding#ACCEPTED_LENGTH} characters
     */
    public Rating rate(RatingVerdict verdict, @Nullable String text) {
        requireKnown(verdict.plus(), numbers(plus), EvaluationRefusal.UNKNOWN_PLUS_NUMBERS);
        requireKnown(verdict.minus(), numbers(minus), EvaluationRefusal.UNKNOWN_MINUS_NUMBERS);
        requireMarks(verdict.marks());

        Set<Integer> ratedPlus = new TreeSet<>(verdict.plus());
        Set<Integer> ratedMinus = new TreeSet<>(verdict.minus());
        List<Finding> plusFound = findings(
                verdict.plusFound(),
                ratedPlus,
                EvaluationRefusal.FOUND_OF_UNMARKED_PLUS,
                EvaluationRefusal.PLUS_FOUND_TWICE);
        List<Finding> minusFound = findings(
                verdict.minusFound(),
                ratedMinus,
                EvaluationRefusal.FOUND_OF_UNMARKED_MINUS,
                EvaluationRefusal.MINUS_FOUND_TWICE);
        List<MinusQuote> found = new ArrayList<>();
        List<MinusQuote> missed = new ArrayList<>();
        for (MinusQuote quote : quotesOf(verdict)) {
            if (text != null && Quotes.foundIn(quote.quote(), text)) {
                found.add(quote);
            } else {
                missed.add(quote);
            }
        }
        Score scored = score(ratedPlus, ratedMinus);
        return new Rating(
                scored.band().key(),
                List.copyOf(ratedPlus),
                List.copyOf(ratedMinus),
                verdict.summary(),
                scored,
                found,
                missed,
                plusFound,
                minusFound);
    }

    /**
     * The verdict's findings of one side in the order of their numbers, checked to name each marked number at most
     * once and to fit a chip.
     */
    private static List<Finding> findings(
            List<Finding> given, Set<Integer> marked, EvaluationRefusal unmarked, EvaluationRefusal twice) {
        Set<Integer> named = new TreeSet<>();
        for (Finding found : given) {
            if (!marked.contains(found.n())) {
                throw new InvalidValueException(unmarked.with(found.n()));
            }
            if (!named.add(found.n())) {
                throw new InvalidValueException(twice.with(found.n()));
            }
            Finding.requireFits(found.words());
        }
        return given.stream().sorted(Comparator.comparingInt(Finding::n)).toList();
    }

    /** The verdict's quotes in the order of their minuses, checked to quote each marked minus at most once. */
    private static List<MinusQuote> quotesOf(RatingVerdict verdict) {
        Set<Integer> quoted = new TreeSet<>();
        for (MinusQuote quote : verdict.minusQuotes()) {
            if (!verdict.minus().contains(quote.n())) {
                throw new InvalidValueException(EvaluationRefusal.QUOTE_OF_UNMARKED_MINUS.with(quote.n()));
            }
            if (!quoted.add(quote.n())) {
                throw new InvalidValueException(EvaluationRefusal.MINUS_QUOTED_TWICE.with(quote.n()));
            }
        }
        return verdict.minusQuotes().stream()
                .sorted(Comparator.comparingInt(MinusQuote::n))
                .toList();
    }

    /**
     * Scores a rating again with the weights of these criteria, keeping its pluses and minuses. A number these
     * criteria do not have weighs 0. A rating of the {@value Rating#LEGACY_WATCH} group stays as it is.
     */
    public Rating rescore(Rating rating) {
        if (rating.legacyWatch()) {
            return rating;
        }
        return rating.withScore(rating.minus(), score(rating.plus(), rating.minus()));
    }

    /**
     * The score of these pluses and minuses: the sum of their weights, scaled to 0 to 100 between {@link #lowest()}
     * and {@link #highest()} ({@link Score}). A number these criteria do not have weighs 0.
     */
    public Score score(Collection<Integer> plusNumbers, Collection<Integer> minusNumbers) {
        int raw = weigh(plus, plusNumbers) + weigh(minus, minusNumbers);
        return Score.of(raw, lowest(), highest());
    }

    /** The highest raw score: the sum of the positive weights. */
    public int highest() {
        return Stream.concat(plus.stream(), minus.stream())
                .mapToInt(Rule::weight)
                .filter(w -> w > 0)
                .sum();
    }

    /** The lowest raw score: the sum of the negative weights. */
    public int lowest() {
        return Stream.concat(plus.stream(), minus.stream())
                .mapToInt(Rule::weight)
                .filter(w -> w < 0)
                .sum();
    }

    /**
     * Whether {@code other} judges vacancies the same way and differs at most in the weights and the labels: a vacancy
     * evaluated with one needs only a new score under the other, no new evaluation.
     */
    public boolean sameRulesAs(Criteria other) {
        return sameFilterAs(other)
                && unweighted(plus).equals(unweighted(other.plus))
                && unweighted(minus).equals(unweighted(other.minus));
    }

    /** Whether {@code other} filters vacancies the same way: the same hard rules, but for their labels, and notes. */
    public boolean sameFilterAs(Criteria other) {
        return unlabelled(hardRules).equals(unlabelled(other.hardRules)) && notes.equals(other.notes);
    }

    /**
     * Why the user may reject a vacancy under these criteria: each hard rule that rejects, in its order, then each
     * minus in its order, then {@value RejectReason#OTHER}.
     */
    public List<RejectReason> rejectReasons() {
        List<RejectReason> reasons = new ArrayList<>();
        for (HardRule rule : hardRules) {
            if (rule.rejects()) {
                reasons.add(new RejectReason(rule.key(), rule.label()));
            }
        }
        for (Rule rule : minus) {
            reasons.add(new RejectReason(RejectReason.minusKey(rule.n()), rule.name()));
        }
        reasons.add(RejectReason.other());
        return List.copyOf(reasons);
    }

    /** The hard rule with this key; empty when there is none. */
    public Optional<HardRule> hardRule(String key) {
        return hardRules.stream().filter(rule -> rule.key().equals(key)).findFirst();
    }

    /**
     * Checks the marks an agent set: each one names a hard rule that marks (it has {@code unclear}), or is the
     * built-in {@value #OTHER} with the agent's text.
     *
     * @throws InvalidValueException naming the unknown keys
     */
    public void requireMarks(Collection<Mark> marks) {
        List<String> unknown = marks.stream()
                .map(Mark::key)
                .filter(key -> !OTHER.equals(key)
                        && hardRule(key).filter(HardRule::marks).isEmpty())
                .distinct()
                .toList();
        if (!unknown.isEmpty()) {
            throw new InvalidValueException(EvaluationRefusal.UNKNOWN_MARKS.with(unknown.toString(), OTHER));
        }
    }

    /** @throws InvalidValueException when no hard rule with the key rejects (has {@code fail}) */
    public void requireRejecting(String key) {
        if (hardRule(key).filter(HardRule::rejects).isEmpty()) {
            throw new InvalidValueException(EvaluationRefusal.UNKNOWN_REJECTING_RULE.with(key));
        }
    }

    /** Labels name rules for people; the agent judges by the rest. */
    private static List<HardRule> unlabelled(List<HardRule> rules) {
        return rules.stream()
                .map(rule -> new HardRule(
                        rule.key(), rule.key(), rule.fail(), rule.unclear(), rule.pass(), rule.countries()))
                .toList();
    }

    private static List<Rule> unweighted(List<Rule> rules) {
        return rules.stream().map(rule -> new Rule(rule.n(), rule.text(), 0)).toList();
    }

    private static int weigh(List<Rule> rules, Collection<Integer> numbers) {
        Set<Integer> distinct = new HashSet<>(numbers);
        return rules.stream()
                .filter(rule -> distinct.contains(rule.n()))
                .mapToInt(Rule::weight)
                .sum();
    }

    private static <T, K> void requireUnique(List<T> items, Function<T, K> key, EvaluationRefusal duplicate) {
        Set<K> seen = new HashSet<>();
        for (T item : items) {
            if (!seen.add(key.apply(item))) {
                throw new InvalidValueException(duplicate.with(String.valueOf(key.apply(item))));
            }
        }
    }

    private static void requireKnown(List<Integer> numbers, Set<Integer> known, EvaluationRefusal refusal) {
        List<Integer> unknown =
                numbers.stream().filter(n -> !known.contains(n)).distinct().toList();
        if (!unknown.isEmpty()) {
            throw new InvalidValueException(refusal.with(unknown.toString()));
        }
    }

    private static Set<Integer> numbers(List<Rule> rules) {
        return new HashSet<>(rules.stream().map(Rule::n).toList());
    }

    /**
     * A hard rule: when a vacancy is filtered out, when it passes with a mark, and what passes. A vacancy that
     * fails it gets {@code filter.criterion} = {@code key}; one the rule marks gets the key in its marks.
     *
     * @param key     made of the label on the first save ({@link #keyFor}) and never changed after, since evaluated
     *                vacancies refer to it; {@value #COMPANY_BLOCKED}, {@value RejectReason#OTHER},
     *                {@code minus_<n>} and the keys of {@link SystemFlag}s are reserved
     * @param label   the name people see, such as {@code Language}
     * @param fail    when the vacancy is filtered out; the agent rejects only on an explicit phrase in the text;
     *                {@code null} when the rule only marks
     * @param unclear when the vacancy passes with this rule's mark; {@code null} when the rule never marks
     * @param pass      what passes, a hint for the agent; {@code null} when the rule gives none
     * @param countries the ISO 3166 codes of the countries the rule allows places in, only on a rule that rejects: a
     *                  rejection by it that rests on the city of a vacancy all of whose places lie in them is not
     *                  taken ({@link SystemFlag#PLACE_IN_ALLOWED_COUNTRY}); empty when the rule names none, and then
     *                  no such check applies
     */
    public record HardRule(
            String key,
            String label,
            @Nullable String fail,
            @Nullable String unclear,
            @Nullable String pass,
            List<String> countries) {

        /** The criterion of a vacancy filtered out because its company is blocked. */
        public static final String COMPANY_BLOCKED = "company_blocked";

        private static final Pattern KEY = Pattern.compile("[a-z0-9]+(_[a-z0-9]+)*");
        private static final Pattern NOT_KEY = Pattern.compile("[^a-z0-9]+");
        private static final Pattern MARKS = Pattern.compile("\\p{M}+");
        private static final Set<String> ISO_COUNTRIES = Set.of(Locale.getISOCountries());

        public HardRule {
            Texts.requireNonBlank(key, "key");
            if (!KEY.matcher(key).matches()) {
                throw new InvalidValueException(EvaluationRefusal.KEY_FORMAT.with(key));
            }
            if (reserved(key)) {
                throw new InvalidValueException(EvaluationRefusal.KEY_RESERVED.with(key));
            }
            label = Texts.requireNonBlank(label, "label").strip();
            fail = Texts.blankToNull(fail);
            unclear = Texts.blankToNull(unclear);
            pass = Texts.blankToNull(pass);
            if (fail == null && unclear == null) {
                throw new InvalidValueException(EvaluationRefusal.RULE_WITHOUT_OUTCOME.with(label));
            }
            countries = countryCodes(label, countries);
            if (fail == null && !countries.isEmpty()) {
                throw new InvalidValueException(EvaluationRefusal.COUNTRIES_WITHOUT_FAIL.with(label));
            }
        }

        /** A rule that names no countries. */
        public HardRule(
                String key, String label, @Nullable String fail, @Nullable String unclear, @Nullable String pass) {
            this(key, label, fail, unclear, pass, List.of());
        }

        /**
         * Whether the rule allows places in every one of {@code placeCountries}: it names countries, and each of them
         * is among those. A vacancy whose places are unknown, or that is remote, gives none and is not allowed.
         *
         * @param placeCountries the countries of the places of a vacancy
         */
        public boolean allowsAll(Set<String> placeCountries) {
            return !countries.isEmpty() && !placeCountries.isEmpty() && countries.containsAll(placeCountries);
        }

        /** Whether a vacancy can be filtered out by this rule. */
        public boolean rejects() {
            return fail != null;
        }

        /** Whether a vacancy can pass with this rule's mark. */
        public boolean marks() {
            return unclear != null;
        }

        /**
         * A key made of a label, for a rule saved the first time: lower case letters and digits joined by {@code _},
         * accents dropped ({@code Office days} gives {@code office_days}). A key already taken or reserved gets a
         * number ({@code language_2}); a label without a Latin letter or digit gives {@code rule}.
         *
         * @param taken the keys of the other rules
         */
        public static String keyFor(String label, Set<String> taken) {
            String plain = MARKS.matcher(Normalizer.normalize(label, Normalizer.Form.NFKD))
                    .replaceAll("");
            String base = NOT_KEY.matcher(plain.toLowerCase(Locale.ROOT))
                    .replaceAll("_")
                    .replaceAll("^_+|_+$", "");
            if (base.isEmpty()) {
                base = "rule";
            }
            String key = base;
            for (int n = 2; taken.contains(key) || reserved(key); n++) {
                key = base + "_" + n;
            }
            return key;
        }

        /** The codes upper case, each once, in their order. */
        private static List<String> countryCodes(String label, List<String> given) {
            Set<String> codes = new LinkedHashSet<>();
            for (String code : given) {
                String upper = Objects.requireNonNull(code, "country").strip().toUpperCase(Locale.ROOT);
                if (!ISO_COUNTRIES.contains(upper)) {
                    throw new InvalidValueException(EvaluationRefusal.COUNTRY_NOT_ISO.with(label, code));
                }
                codes.add(upper);
            }
            return List.copyOf(codes);
        }

        private static boolean reserved(String key) {
            return COMPANY_BLOCKED.equals(key) || RejectReason.reserved(key) || SystemFlag.isSystem(key);
        }
    }

    /**
     * A mark the agent set on a vacancy: the key of a hard rule that marks, or {@value #OTHER} with the agent's own
     * text.
     *
     * @param text the agent's words for an {@value #OTHER} mark ({@link #other} bounds their length, a stored one
     *             may be longer); {@code null} for a mark of a hard rule
     */
    public record Mark(String key, @Nullable String text) {

        public Mark {
            Texts.requireNonBlank(key, "key");
            text = Texts.blankToNull(text);
            if (OTHER.equals(key) && text == null) {
                throw new InvalidValueException(EvaluationRefusal.OTHER_WITHOUT_TEXT.with(OTHER, OTHER_MAX_LENGTH));
            }
            if (!OTHER.equals(key) && text != null) {
                throw new InvalidValueException(EvaluationRefusal.TEXT_NOT_OTHER.with(OTHER, key));
            }
        }

        /**
         * The mark in words: the agent's own for an {@value #OTHER} mark, else the label of its hard rule.
         *
         * @param ratedBy the criteria the vacancy was judged by; {@code null} when that version is gone, and the mark
         *                of a hard rule then reads as its key
         */
        public String label(@Nullable Criteria ratedBy) {
            String words = text;
            if (words != null) {
                return words;
            }
            return Optional.ofNullable(ratedBy)
                    .flatMap(criteria -> criteria.hardRule(key))
                    .map(HardRule::label)
                    .orElse(key);
        }

        /** The mark of a hard rule. */
        public static Mark of(String key) {
            return new Mark(key, null);
        }

        /** The built-in {@value #OTHER} mark with the agent's text of at most {@value #OTHER_MAX_LENGTH} characters. */
        public static Mark other(String text) {
            Mark mark = new Mark(OTHER, text);
            String given = Objects.requireNonNull(mark.text());
            if (given.length() > OTHER_MAX_LENGTH) {
                throw new InvalidValueException(
                        EvaluationRefusal.OTHER_TEXT_TOO_LONG.with(OTHER, given.length(), OTHER_MAX_LENGTH, given));
            }
            return mark;
        }
    }

    /**
     * A numbered plus or minus rule.
     *
     * @param weight what the rule adds to the raw score: 0 or more for a plus, 0 or less for a minus
     * @param label  a short name for people, such as {@code Frontend share}; {@code null} when the start of the text
     *               serves, see {@link #name()}
     */
    public record Rule(
            int n, String text, int weight, @Nullable String label) {

        public Rule {
            if (n < 1) {
                throw new InvalidValueException(EvaluationRefusal.RULE_NUMBER.with());
            }
            Texts.requireNonBlank(text, "text");
            label = Texts.blankToNull(label);
        }

        /** A rule without a label. */
        public Rule(int n, String text, int weight) {
            this(n, text, weight, null);
        }

        /**
         * A short name for a breakdown of the score and a reject reason: the label, or else the text up to its first
         * colon, or all of it.
         */
        public String name() {
            String given = label;
            if (given != null) {
                return given;
            }
            int colon = text.indexOf(':');
            return (colon > 0 ? text.substring(0, colon) : text).strip();
        }
    }
}
