package io.github.akolpako.jobscrawler.application.fake;

import io.github.akolpako.jobscrawler.application.port.in.company.BriefUpdate;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.FilterSubmission;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.RatingSubmission;
import io.github.akolpako.jobscrawler.application.port.in.place.PlaceAnswer;
import io.github.akolpako.jobscrawler.application.port.in.place.SpellingAnswer;
import io.github.akolpako.jobscrawler.application.port.out.cv.CvAdviceModel;
import io.github.akolpako.jobscrawler.application.port.out.cv.CvFitCall;
import io.github.akolpako.jobscrawler.application.port.out.cv.CvFitReply;
import io.github.akolpako.jobscrawler.application.port.out.cv.CvReviewCall;
import io.github.akolpako.jobscrawler.application.port.out.cv.CvReviewReply;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.BriefCall;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.BriefReply;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CardCall;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CardReply;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CardSubmission;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ClaimAnswer;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.EvaluationModel;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.FilterCall;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.FilterReply;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelTarget;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.RatingCall;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.RatingReply;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.RejectionCheckCall;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.RejectionCheckReply;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.TranslationCall;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.TranslationReply;
import io.github.akolpako.jobscrawler.application.port.out.model.ModelCatalog;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderException;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderFailure;
import io.github.akolpako.jobscrawler.domain.company.Company;
import io.github.akolpako.jobscrawler.domain.cv.advice.AdviceChecks;
import io.github.akolpako.jobscrawler.domain.cv.advice.AdvicePriority;
import io.github.akolpako.jobscrawler.domain.cv.advice.CvArea;
import io.github.akolpako.jobscrawler.domain.cv.advice.CvRecommendation;
import io.github.akolpako.jobscrawler.domain.cv.advice.FitKeyword;
import io.github.akolpako.jobscrawler.domain.cv.advice.FitKind;
import io.github.akolpako.jobscrawler.domain.cv.advice.FitRecommendation;
import io.github.akolpako.jobscrawler.domain.cv.advice.KeywordImportance;
import io.github.akolpako.jobscrawler.domain.evaluation.CardVerdict;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria;
import io.github.akolpako.jobscrawler.domain.evaluation.FilterResult.Verdict;
import io.github.akolpako.jobscrawler.domain.evaluation.FilterVerdict;
import io.github.akolpako.jobscrawler.domain.evaluation.RatingVerdict;
import io.github.akolpako.jobscrawler.domain.evaluation.RuleBreach;
import io.github.akolpako.jobscrawler.domain.fixture.OfferedModelFixture;
import io.github.akolpako.jobscrawler.domain.model.ApiKey;
import io.github.akolpako.jobscrawler.domain.model.OfferedModel;
import io.github.akolpako.jobscrawler.domain.model.ProviderAccess;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.model.TokenUsage;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * The provider of the end-to-end server ({@code E2eServer}): it answers the check of a key from the key itself and never leaves the
 * machine. The word a key ends with picks the answer, so a test steers it by the key it types:
 *
 * <ul>
 *   <li>{@code …rejected}: the provider refuses the key;
 *   <li>{@code …offline}: the provider cannot be reached;
 *   <li>{@code …fallback}: Sonnet 5.5 is missing, so Balanced and Better take their second choice;
 *   <li>{@code …newmodel}: the usual models and Sonnet 5.7, which the table does not know;
 *   <li>{@code …nomodel}: only Sonnet 5.7;
 *   <li>any other key: Haiku 5.5, Sonnet 5.5, Sonnet 5 and Opus 5.5.
 * </ul>
 *
 * <p>An OpenAI key is refused or cannot be reached by the same words; any other one opens GPT-6 Luna, GPT-6.1 Terra,
 * GPT-6.2 Sol and GPT-6.3 Astra.
 *
 * <p>As the model of the built-in evaluation it judges a filter batch by fixed sentences: a line of the text naming
 * fluent German, a fixed term, a junior position or an office in Germany fails the hard rule of the example preset it
 * belongs to, quoted as the line; every other vacancy passes, and every place of the batch is unsure. Its check of
 * rejections confirms every one. It lets the text of every card be downloaded. It rates every
 * vacancy with the first plus of the criteria, writes a brief without findings and finds every text in the main
 * language already, so the pages show the texts as they are.
 *
 * <p>As the model of CV advice it gives one general recommendation on the first line of the CV and, for a vacancy,
 * its role as the one keyword and one question about it; a key ending in {@code …busy} gets the answer that the
 * provider limits the requests of the key, so the panels show a failed call.
 */
public final class E2eModelClient implements ModelCatalog, EvaluationModel, CvAdviceModel {

    /** What each call reports it used. */
    public static final TokenUsage USAGE = new TokenUsage(2_400, 350, 0, 0, 0);

    private static final Map<String, String> FAILING_LINES = Map.of(
            "Fliessend Deutsch", "language",
            "fixed term", "employment",
            "junior position", "level",
            "Munich, Germany", "country");

    private static final OfferedModel HAIKU = offered("claude-haiku-5-5", "Claude Haiku 5.5", "haiku");
    private static final OfferedModel SONNET = offered("claude-sonnet-5-5", "Claude Sonnet 5.5", "sonnet");
    private static final OfferedModel SONNET_OLD = offered("claude-sonnet-5", "Claude Sonnet 5", "sonnet");
    private static final OfferedModel OPUS = offered("claude-opus-5-5", "Claude Opus 5.5", "opus");
    private static final OfferedModel NEW_SONNET = offered("claude-sonnet-5-7", "Claude Sonnet 5.7", "sonnet");

    private static final List<OfferedModel> OPENAI = List.of(
            offered("gpt-6-luna", "gpt-6-luna", null),
            offered("gpt-6.1-terra", "gpt-6.1-terra", null),
            offered("gpt-6.2-sol", "gpt-6.2-sol", null),
            offered("gpt-6.3-astra", "gpt-6.3-astra", null));

    /** The last one has no price in the server's list. */
    private static final List<OfferedModel> GEMINI = List.of(
            offered("gemini-4-carbon", "Gemini 4 Carbon", "carbon"),
            offered("gemini-4-neon", "Gemini 4 Neon", "neon"),
            offered("gemini-3.8-flash", "Gemini 3.8 Flash", "flash"),
            offered("gemini-3.5-flash-lite", "Gemini 3.5 Flash-Lite", "flash-lite"),
            offered("gemini-3.9-flash", "Gemini 3.9 Flash", "flash"));

    /** The search suggestions under a brief of Gemini: markup with its own style, as the Google Search returns. */
    public static final String SEARCH_SUGGESTIONS = """
            <style>
            .chips { display: flex; gap: 8px; overflow-x: auto; white-space: nowrap; padding: 12px 2px;
              font: 14px sans-serif; }
            .chip { padding: 8px 14px; border: 1px solid #c7c7c7; border-radius: 20px; color: #1f1f1f;
              background: #fff; text-decoration: none; }
            @media (prefers-color-scheme: dark) {
              .chip { color: #e8e8e8; background: #303134; border-color: #5f6368; }
            }
            </style>
            <div class="chips">
              <a class="chip" href="https://example.com/search?q=company">company reviews</a>
              <a class="chip" href="https://example.com/search?q=salaries">engineering salaries</a>
              <a class="chip" href="https://example.com/search?q=layoffs">layoffs 2026</a>
            </div>
            """;

    @Override
    public List<OfferedModel> modelsQuickly(ProviderKind provider, ProviderAccess access) {
        return models(provider, access);
    }

    @Override
    public List<OfferedModel> models(ProviderKind provider, ProviderAccess access) {
        String value = keyOf(access);
        if (value.endsWith("rejected")) {
            throw new ProviderException(ProviderFailure.KEY_REJECTED, "401 authentication_error (e2e)");
        }
        if (value.endsWith("offline")) {
            throw new ProviderException(ProviderFailure.UNAVAILABLE, "no connection (e2e)");
        }
        if (provider == ProviderKind.OPENAI) {
            return OPENAI;
        }
        if (provider == ProviderKind.GEMINI) {
            return GEMINI;
        }
        if (value.endsWith("fallback")) {
            return List.of(HAIKU, SONNET_OLD, OPUS);
        }
        if (value.endsWith("newmodel")) {
            return List.of(HAIKU, SONNET, SONNET_OLD, OPUS, NEW_SONNET);
        }
        if (value.endsWith("nomodel")) {
            return List.of(NEW_SONNET);
        }
        return List.of(HAIKU, SONNET, SONNET_OLD, OPUS);
    }

    @Override
    public FilterReply filter(FilterCall call) {
        List<FilterSubmission> verdicts =
                call.batch().vacancies().stream().map(E2eModelClient::verdict).toList();
        List<SpellingAnswer> places = call.batch().places().spellings().stream()
                .map(task -> new SpellingAnswer(task.spelling().key(), new PlaceAnswer.Unsure()))
                .toList();
        return new FilterReply.Answered(verdicts, places, USAGE, "e2e answer of " + verdicts.size() + " verdicts");
    }

    @Override
    public RejectionCheckReply checkRejections(RejectionCheckCall call) {
        List<ClaimAnswer> answers =
                call.claims().stream().map(FakeEvaluationModel::confirmed).toList();
        return new RejectionCheckReply.Answered(
                answers, USAGE, "e2e answer of " + answers.size() + " claims", List.of(), null);
    }

    @Override
    public CardReply screenCards(CardCall call) {
        List<CardSubmission> verdicts = call.cards().stream()
                .map(card -> new CardSubmission(
                        Objects.requireNonNull(card.id(), "stored vacancy has no id"),
                        card.role(),
                        CardVerdict.DOWNLOAD))
                .toList();
        return new CardReply.Answered(
                verdicts, USAGE, "e2e answer of " + verdicts.size() + " cards", List.of(), null, 0);
    }

    @Override
    public RatingReply rate(RatingCall call) {
        List<Integer> plus = call.batch().criteria().criteria().plus().stream()
                .limit(1)
                .map(Criteria.Rule::n)
                .toList();
        List<RatingSubmission> ratings = call.batch().vacancies().stream()
                .map(vacancy -> new RatingSubmission(
                        Objects.requireNonNull(vacancy.id(), "stored vacancy has no id"),
                        new RatingVerdict(plus, List.of(), List.of(), "Rated by the e2e model")))
                .toList();
        return new RatingReply.Answered(ratings, USAGE, "e2e answer of " + ratings.size() + " ratings");
    }

    @Override
    public BriefReply brief(BriefCall call) {
        if (keyOf(call.target().access()).endsWith("nosearch")) {
            throw new ProviderException(ProviderFailure.WEB_SEARCH_UNAVAILABLE, "403 no Google Search (e2e)");
        }
        BriefUpdate brief = new BriefUpdate(
                BriefUpdate.Kind.SHORT, "About " + call.company() + ": not found (e2e)", null, null, null);
        if (call.target().provider() == ProviderKind.GEMINI) {
            brief = brief.withSearch(
                    List.of(new Company.WebPage("https://www.example.com/company", call.company())),
                    List.of(SEARCH_SUGGESTIONS));
        }
        return new BriefReply.Written(brief, USAGE);
    }

    @Override
    public TranslationReply translate(TranslationCall call) {
        return new TranslationReply.Translated(call.language().key(), null, USAGE);
    }

    @Override
    public boolean searchesWeb(ProviderKind provider) {
        return true;
    }

    @Override
    public CvReviewReply review(CvReviewCall call) {
        busy(call.target());
        return new CvReviewReply.Answered(
                List.of(new CvRecommendation(
                        CvArea.HEADLINE,
                        AdvicePriority.HIGH,
                        firstLine(call.cvText()),
                        "The headline does not say what you do (e2e)",
                        "Name your role and your main skill in the first line (e2e)")),
                USAGE,
                "e2e review");
    }

    @Override
    public CvFitReply fit(CvFitCall call) {
        busy(call.target());
        String role = call.vacancy().role();
        return new CvFitReply.Answered(
                List.of(new FitKeyword(
                        role.length() > AdviceChecks.MAX_TERM ? role.substring(0, AdviceChecks.MAX_TERM) : role,
                        List.of(),
                        KeywordImportance.REQUIRED,
                        role)),
                List.of(new FitRecommendation(
                        FitKind.ADD_IF_TRUE,
                        AdvicePriority.MEDIUM,
                        role,
                        "",
                        "If you worked as this, say so in your summary (e2e)")),
                USAGE,
                "e2e fit");
    }

    private static void busy(ModelTarget target) {
        if (keyOf(target.access()).endsWith("busy")) {
            throw new ProviderException(ProviderFailure.RATE_LIMITED, "429 rate_limit_error (e2e)");
        }
    }

    private static String keyOf(ProviderAccess access) {
        return switch (access) {
            case ProviderAccess.Key(ApiKey key) -> key.value();
        };
    }

    private static String firstLine(String text) {
        String line = text.strip().lines().findFirst().orElse("").strip();
        return line.length() > AdviceChecks.MAX_QUOTE ? line.substring(0, AdviceChecks.MAX_QUOTE) : line;
    }

    private static FilterSubmission verdict(Vacancy vacancy) {
        String text = vacancy.text();
        List<RuleBreach> breaches = text == null
                ? List.of()
                : text.lines()
                        .map(String::strip)
                        .flatMap(line -> FAILING_LINES.entrySet().stream()
                                .filter(failing -> line.contains(failing.getKey()))
                                .map(failing -> new RuleBreach(failing.getValue(), line)))
                        .toList();
        return new FilterSubmission(
                Objects.requireNonNull(vacancy.id(), "stored vacancy has no id"),
                vacancy.role(),
                new FilterVerdict(breaches.isEmpty() ? Verdict.PASS : Verdict.REJECT, breaches, List.of()));
    }

    private static OfferedModel offered(String id, String name, @Nullable String line) {
        return OfferedModelFixture.of(id, name, line).build();
    }
}
