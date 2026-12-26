package io.github.akolpako.jobscrawler.application.fake;

import io.github.akolpako.jobscrawler.application.port.in.company.BriefUpdate;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.FilterSubmission;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.RatingSubmission;
import io.github.akolpako.jobscrawler.application.port.in.place.SpellingAnswer;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.BriefCall;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.BriefReply;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CardCall;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CardReply;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CardSubmission;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ClaimAnswer;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.EvaluationModel;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.FilterCall;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.FilterReply;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.InvalidPart;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelTarget;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.RatingCall;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.RatingReply;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.RejectionCheckCall;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.RejectionCheckReply;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.RejectionClaim;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.TranslationCall;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.TranslationReply;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderException;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderFailure;
import io.github.akolpako.jobscrawler.domain.company.Company;
import io.github.akolpako.jobscrawler.domain.evaluation.CardVerdict;
import io.github.akolpako.jobscrawler.domain.evaluation.FilterResult.Verdict;
import io.github.akolpako.jobscrawler.domain.evaluation.FilterVerdict;
import io.github.akolpako.jobscrawler.domain.evaluation.RatingVerdict;
import io.github.akolpako.jobscrawler.domain.evaluation.RuleBreach;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.model.TokenUsage;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import java.time.YearMonth;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;

/**
 * A model that answers each call by the next step of its script, and once the script is used up by
 * {@link #passingAll}; it records every call it got. Every answer uses {@link #USAGE} unless {@link #cardsAnswered(List, TokenUsage)} is given another.
 */
public final class FakeEvaluationModel implements EvaluationModel {

    /** What each call uses. */
    public static final TokenUsage USAGE = new TokenUsage(1_000, 200, 0, 0, 0);

    private final Deque<Function<FilterCall, FilterReply>> script = new ArrayDeque<>();
    private final List<FilterCall> calls = new ArrayList<>();
    private Function<FilterCall, FilterReply> otherwise = FakeEvaluationModel::passingAll;
    private final Deque<Function<RatingCall, RatingReply>> ratingScript = new ArrayDeque<>();
    private final List<RatingCall> ratingCalls = new ArrayList<>();
    private final Deque<Function<BriefCall, BriefReply>> briefScript = new ArrayDeque<>();
    private final List<BriefCall> briefCalls = new ArrayList<>();
    private Function<BriefCall, BriefReply> otherBriefs = FakeEvaluationModel::plainBrief;
    private final Deque<Function<TranslationCall, TranslationReply>> translationScript = new ArrayDeque<>();
    private final List<TranslationCall> translationCalls = new ArrayList<>();
    private final Deque<Function<CardCall, CardReply>> cardScript = new ArrayDeque<>();
    private final List<CardCall> cardCalls = new ArrayList<>();
    private final Deque<Function<RejectionCheckCall, RejectionCheckReply>> checkScript = new ArrayDeque<>();
    private final List<RejectionCheckCall> checkCalls = new ArrayList<>();
    private boolean searchesWeb = true;

    public List<CardCall> cardCalls() {
        return List.copyOf(cardCalls);
    }

    /** The ids of the cards of each card call, in the order of the calls. */
    public List<List<String>> screenedCards() {
        return cardCalls.stream()
                .map(call ->
                        call.cards().stream().map(FakeEvaluationModel::idOf).toList())
                .toList();
    }

    /** Answers the next card call so; once the script is used up by {@link #downloadingAll}. */
    public FakeEvaluationModel thenScreens(Function<CardCall, CardReply> reply) {
        cardScript.add(reply);
        return this;
    }

    /** Fails the next card call as the provider would. */
    public FakeEvaluationModel thenScreeningFails(ProviderFailure failure) {
        return thenScreens(call -> {
            throw new ProviderException(failure, "Anthropic answered with " + failure);
        });
    }

    @Override
    public CardReply screenCards(CardCall call) {
        cardCalls.add(call);
        Function<CardCall, CardReply> next = cardScript.poll();
        return next == null ? downloadingAll(call) : next.apply(call);
    }

    /** Lets the text of every card be downloaded. */
    public static CardReply downloadingAll(CardCall call) {
        return cardsAnswered(
                call.cards().stream().map(FakeEvaluationModel::cardDownload).toList());
    }

    public static CardReply cardsAnswered(List<CardSubmission> verdicts) {
        return cardsAnswered(verdicts, USAGE);
    }

    public static CardReply cardsAnswered(List<CardSubmission> verdicts, TokenUsage usage) {
        return new CardReply.Answered(verdicts, usage, "cards " + verdicts.size(), List.of(), null, 0);
    }

    public static CardReply malformedCards(String problem) {
        return new CardReply.Malformed(problem, USAGE, "a text without the tool call", null);
    }

    public static CardSubmission cardDownload(Vacancy card) {
        return new CardSubmission(idOf(card), card.role(), CardVerdict.DOWNLOAD);
    }

    public static CardSubmission cardLater(Vacancy card) {
        return new CardSubmission(idOf(card), card.role(), CardVerdict.LATER);
    }

    /** A rejection of the card on the hard rule {@code rule} with {@code quote}. */
    public static CardSubmission cardReject(Vacancy card, String rule, String quote) {
        return new CardSubmission(
                idOf(card),
                card.role(),
                new CardVerdict(CardVerdict.Answer.REJECT, List.of(new RuleBreach(rule, quote))));
    }

    /** Answers the next translation call so; once the script is used up by {@link #fromGerman}. */
    public FakeEvaluationModel thenTranslates(Function<TranslationCall, TranslationReply> reply) {
        translationScript.add(reply);
        return this;
    }

    /** Fails the next translation call as the provider would. */
    public FakeEvaluationModel thenTranslationFails(ProviderFailure failure) {
        return thenTranslates(call -> {
            throw new ProviderException(failure, "Anthropic answered with " + failure);
        });
    }

    public List<TranslationCall> translationCalls() {
        return List.copyOf(translationCalls);
    }

    @Override
    public TranslationReply translate(TranslationCall call) {
        translationCalls.add(call);
        Function<TranslationCall, TranslationReply> next = translationScript.poll();
        return next == null ? fromGerman(call) : next.apply(call);
    }

    /** The text is German, and its translation is the text marked with the target language. */
    public static TranslationReply fromGerman(TranslationCall call) {
        return new TranslationReply.Translated("de", "[" + call.language().key() + "] " + call.text(), USAGE);
    }

    /** The text is in the target language already. */
    public static TranslationReply inTargetLanguage(TranslationCall call) {
        return new TranslationReply.Translated(call.language().key(), null, USAGE);
    }

    public static TranslationReply noTranslation(String problem) {
        return new TranslationReply.NotTranslated(problem, USAGE);
    }

    /** Answers the next rating call so; once the script is used up every vacancy is rated with plus 1. */
    public FakeEvaluationModel thenRates(Function<RatingCall, RatingReply> reply) {
        ratingScript.add(reply);
        return this;
    }

    /** Fails the next rating call as the provider would. */
    public FakeEvaluationModel thenRatingFails(ProviderFailure failure) {
        return thenRates(call -> {
            throw new ProviderException(failure, "Anthropic answered with " + failure);
        });
    }

    /** Answers the next brief call so; once the script is used up by {@link #plainBrief}. */
    public FakeEvaluationModel thenBriefs(Function<BriefCall, BriefReply> reply) {
        briefScript.add(reply);
        return this;
    }

    /** Fails the next brief call as the provider would. */
    public FakeEvaluationModel thenBriefFails(ProviderFailure failure) {
        return thenBriefs(call -> {
            throw new ProviderException(failure, "Anthropic answered with " + failure);
        });
    }

    /** A provider without a web search. */
    public FakeEvaluationModel withoutWebSearch() {
        this.searchesWeb = false;
        return this;
    }

    public List<RatingCall> ratingCalls() {
        return List.copyOf(ratingCalls);
    }

    public List<BriefCall> briefCalls() {
        return List.copyOf(briefCalls);
    }

    @Override
    public RatingReply rate(RatingCall call) {
        ratingCalls.add(call);
        Function<RatingCall, RatingReply> next = ratingScript.poll();
        return next == null ? ratingAll(call) : next.apply(call);
    }

    @Override
    public BriefReply brief(BriefCall call) {
        briefCalls.add(call);
        Function<BriefCall, BriefReply> next = briefScript.poll();
        return (next == null ? otherBriefs : next).apply(call);
    }

    @Override
    public boolean searchesWeb(ProviderKind provider) {
        return searchesWeb;
    }

    /** Every vacancy of the batch gets plus 1 and a summary. */
    public static RatingReply ratingAll(RatingCall call) {
        return rated(call.batch().vacancies().stream()
                .map(vacancy -> new RatingSubmission(
                        idOf(vacancy), new RatingVerdict(List.of(1), List.of(), List.of(), "Fits")))
                .toList());
    }

    public static RatingReply rated(List<RatingSubmission> ratings) {
        return new RatingReply.Answered(ratings, USAGE, "ratings " + ratings.size());
    }

    /** The ratings given, and parts on other vacancies not in shape. */
    public static RatingReply rated(List<RatingSubmission> ratings, List<InvalidPart> invalid) {
        return new RatingReply.Answered(ratings, USAGE, "ratings " + ratings.size(), invalid);
    }

    public static RatingReply malformedRating(String problem) {
        return new RatingReply.Malformed(problem, USAGE, "a text without the tool call");
    }

    /** A brief without findings. */
    public static BriefReply plainBrief(BriefCall call) {
        return new BriefReply.Written(
                new BriefUpdate(BriefUpdate.Kind.SHORT, "About " + call.company() + ": not found", null, null, null),
                USAGE);
    }

    /** A brief that found one red flag of {@code month}. */
    public static BriefReply flaggedBrief(YearMonth month) {
        return new BriefReply.Written(
                new BriefUpdate(
                        BriefUpdate.Kind.SHORT,
                        "Layoffs in " + month,
                        List.of(new Company.RedFlag("Layoffs", "https://example.com/news", month)),
                        null,
                        null),
                USAGE);
    }

    public static BriefReply noBrief(String problem) {
        return new BriefReply.NotWritten(problem, USAGE);
    }

    /** A refused brief whose search read {@code sources}. */
    public static BriefReply refusedBriefAfterSearch(String answer, String problem, Company.WebPage... sources) {
        return new BriefReply.Refused(answer, problem, USAGE, List.of(sources));
    }

    /** A brief the server does not take, as {@code answer} gave it. */
    public static BriefReply refusedBrief(String answer, String problem) {
        return new BriefReply.Refused(answer, problem, USAGE);
    }

    /** Answers the next call so. */
    public FakeEvaluationModel then(Function<FilterCall, FilterReply> reply) {
        script.add(reply);
        return this;
    }

    /** Fails the next call as the provider would. */
    public FakeEvaluationModel thenFails(ProviderFailure failure) {
        return then(call -> {
            throw new ProviderException(failure, "Anthropic answered with " + failure);
        });
    }

    /**
     * The provider refuses the next call for a while, as a client sees it that waits to retry: {@code meanwhile}
     * happens during the pause, then the call ends {@link ProviderFailure#CANCELLED} when the run gave it up, or every
     * vacancy passes.
     */
    public FakeEvaluationModel thenWaitsToRetry(Runnable meanwhile) {
        return then(call -> {
            meanwhile.run();
            givenUp(call.target());
            return passingAll(call);
        });
    }

    /** As {@link #thenWaitsToRetry} for the next rating call; every vacancy is rated with plus 1 when not given up. */
    public FakeEvaluationModel thenRatingWaitsToRetry(Runnable meanwhile) {
        return thenRates(call -> {
            meanwhile.run();
            givenUp(call.target());
            return ratingAll(call);
        });
    }

    private static void givenUp(ModelTarget target) {
        if (target.cancel().cancelled()) {
            throw new ProviderException(ProviderFailure.CANCELLED, "The call was given up while waiting to retry");
        }
    }

    /** Answers every call after the script so. */
    public FakeEvaluationModel always(Function<FilterCall, FilterReply> reply) {
        this.otherwise = reply;
        return this;
    }

    public List<FilterCall> calls() {
        return List.copyOf(calls);
    }

    /** The ids of the vacancies of each call, in the order of the calls. */
    public List<List<String>> batches() {
        return calls.stream()
                .map(call -> call.batch().vacancies().stream().map(Vacancy::id).toList())
                .toList();
    }

    @Override
    public FilterReply filter(FilterCall call) {
        calls.add(call);
        Function<FilterCall, FilterReply> next = script.poll();
        return (next == null ? otherwise : next).apply(call);
    }

    /** Answers the next check of rejections so; once the script is used up by {@link #confirmingAll}. */
    public FakeEvaluationModel thenChecks(Function<RejectionCheckCall, RejectionCheckReply> reply) {
        checkScript.add(reply);
        return this;
    }

    /** Fails the next check of rejections as the provider would. */
    public FakeEvaluationModel thenCheckFails(ProviderFailure failure) {
        return thenChecks(call -> {
            throw new ProviderException(failure, "Anthropic answered with " + failure);
        });
    }

    public List<RejectionCheckCall> checkCalls() {
        return List.copyOf(checkCalls);
    }

    @Override
    public RejectionCheckReply checkRejections(RejectionCheckCall call) {
        checkCalls.add(call);
        Function<RejectionCheckCall, RejectionCheckReply> next = checkScript.poll();
        return next == null ? confirmingAll(call) : next.apply(call);
    }

    /** Every claim is broken, by the whole {@code fail} of its rule. */
    public static RejectionCheckReply confirmingAll(RejectionCheckCall call) {
        return checked(
                call.claims().stream().map(FakeEvaluationModel::confirmed).toList());
    }

    public static RejectionCheckReply checked(List<ClaimAnswer> answers) {
        return checked(answers, List.of());
    }

    /** The answers given, and answers on other claims not in shape. */
    public static RejectionCheckReply checked(List<ClaimAnswer> answers, List<InvalidPart> invalid) {
        return new RejectionCheckReply.Answered(answers, USAGE, "check " + answers.size(), invalid, null);
    }

    public static RejectionCheckReply malformedCheck(String problem) {
        return new RejectionCheckReply.Malformed(problem, USAGE, "a text without the tool call", null);
    }

    public static ClaimAnswer confirmed(RejectionClaim claim) {
        return new ClaimAnswer(
                claim.id(),
                claim.quote(),
                Objects.requireNonNull(claim.rule().fail(), "a claimed rule rejects"),
                ClaimAnswer.Breaks.YES);
    }

    public static ClaimAnswer denied(RejectionClaim claim) {
        return new ClaimAnswer(claim.id(), claim.quote(), "", ClaimAnswer.Breaks.NO);
    }

    /** Every vacancy of the batch passes; places are left unanswered. */
    public static FilterReply passingAll(FilterCall call) {
        return answered(
                call.batch().vacancies().stream().map(FakeEvaluationModel::pass).toList(), List.of());
    }

    public static FilterReply answered(List<FilterSubmission> verdicts, List<SpellingAnswer> places) {
        return new FilterReply.Answered(verdicts, places, USAGE, "answer " + verdicts.size());
    }

    /** The verdicts and places given, and parts on other vacancies not in shape. */
    public static FilterReply answered(
            List<FilterSubmission> verdicts, List<SpellingAnswer> places, List<InvalidPart> invalid) {
        return new FilterReply.Answered(
                verdicts, places, USAGE, "answer " + verdicts.size(), invalid, List.of(), null, 0);
    }

    /** The verdicts given, and answers on places not in shape. */
    public static FilterReply answeredWithWrongPlaces(List<FilterSubmission> verdicts, List<InvalidPart> places) {
        return new FilterReply.Answered(
                verdicts, List.of(), USAGE, "answer " + verdicts.size(), List.of(), places, null, 0);
    }

    public static FilterReply malformed(String problem) {
        return new FilterReply.Malformed(problem, USAGE, "a text without the tool call");
    }

    public static FilterSubmission pass(Vacancy vacancy) {
        return new FilterSubmission(
                idOf(vacancy), vacancy.role(), new FilterVerdict(Verdict.PASS, List.of(), List.of()));
    }

    /** A rejection on the hard rule {@code rule} quoting {@code quote}. */
    public static FilterSubmission reject(Vacancy vacancy, String rule, String quote) {
        return new FilterSubmission(
                idOf(vacancy),
                vacancy.role(),
                new FilterVerdict(Verdict.REJECT, List.of(new RuleBreach(rule, quote)), List.of()));
    }

    /** A rejection on the hard rule {@code rule} quoting the whole text of the vacancy. */
    public static FilterSubmission reject(Vacancy vacancy, String rule) {
        return new FilterSubmission(
                idOf(vacancy),
                vacancy.role(),
                new FilterVerdict(
                        Verdict.REJECT,
                        List.of(new RuleBreach(rule, Objects.requireNonNullElse(vacancy.text(), vacancy.role()))),
                        List.of()));
    }

    /** A verdict under the vacancy's id with another role, which the server refuses. */
    public static FilterSubmission wrongRole(Vacancy vacancy) {
        return new FilterSubmission(
                idOf(vacancy), "Not " + vacancy.role(), new FilterVerdict(Verdict.PASS, List.of(), List.of()));
    }

    private static String idOf(Vacancy vacancy) {
        return Objects.requireNonNull(vacancy.id(), "stored vacancy has no id");
    }
}
