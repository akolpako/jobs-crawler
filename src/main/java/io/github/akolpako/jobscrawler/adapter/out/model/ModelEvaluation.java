package io.github.akolpako.jobscrawler.adapter.out.model;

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
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelCorrection;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelTarget;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.RatingCall;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.RatingReply;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.RejectionCheckCall;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.RejectionCheckReply;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.TranslationCall;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.TranslationReply;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.shared.LanguageCheck;
import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * The part of the model adapter every provider shares: it puts a step of the evaluation into messages, asks for the
 * answer as a call of a tool with a strict schema and reads the answer into the records of the application. An answer
 * not in the shape asked for is a {@link FilterReply.Malformed}, which the run hands back for a correction.
 */
@Component
class ModelEvaluation implements EvaluationModel {

    private static final Logger log = LoggerFactory.getLogger(ModelEvaluation.class);

    static final String SUBMIT_FILTER = "submit_filter";
    static final String SUBMIT_FILTER_CHECK = "submit_filter_check";
    static final String SUBMIT_CARD_CHECK = "submit_card_check";
    static final String SUBMIT_RATING = "submit_rating";
    static final String SAVE_BRIEF = "save_brief";
    static final String SAVE_TRANSLATION = "save_translation";

    /** The most tokens of a filter answer; ten verdicts with quotes and ten places come to about a thousand. */
    static final int FILTER_MAX_TOKENS = 4_000;

    /** Of the check of a whole batch of rejections by several rules each. */
    static final int FILTER_CHECK_MAX_TOKENS = 4_000;

    /** The most tokens of a card answer; forty verdicts, a few of them with quotes, come to about three thousand. */
    static final int CARD_MAX_TOKENS = 8_000;

    /** The most tokens of a rating answer; a batch keeps a company together, so it may hold more than ten. */
    static final int RATING_MAX_TOKENS = 8_000;

    /**
     * For a model that thinks only to rate: its thinking counts as output too, and a cut answer is asked for and paid
     * again.
     */
    static final int THINKING_RATING_MAX_TOKENS = 24_000;

    /** The most tokens of a brief besides what the searches bring in. */
    static final int BRIEF_MAX_TOKENS = 4_000;

    /** The most web searches of one brief. */
    static final int BRIEF_SEARCHES = 3;

    /** The most tokens of a translation; a long vacancy text comes to about four thousand. */
    static final int TRANSLATION_MAX_TOKENS = 6_000;

    private final ProviderClients clients;
    private final JsonMapper json;
    private final JsonNode filterSchema;
    private final JsonNode filterCheckSchema;
    private final JsonNode cardSchema;
    private final JsonNode ratingSchema;
    private final JsonNode briefSchema;
    private final JsonNode translationSchema;

    ModelEvaluation(ProviderClients clients, JsonMapper json) {
        this.clients = clients;
        this.json = json;
        this.filterSchema = schema(json, SUBMIT_FILTER);
        this.filterCheckSchema = schema(json, SUBMIT_FILTER_CHECK);
        this.cardSchema = schema(json, SUBMIT_CARD_CHECK);
        this.ratingSchema = schema(json, SUBMIT_RATING);
        this.briefSchema = schema(json, SAVE_BRIEF);
        this.translationSchema = schema(json, SAVE_TRANSLATION);
    }

    @Override
    public boolean searchesWeb(ProviderKind provider) {
        return clients.client(provider).capabilities().webSearch();
    }

    @Override
    public RatingReply rate(RatingCall call) {
        ModelTarget target = call.target();
        ProviderReply reply = clients.client(target.provider())
                .send(
                        target.access(),
                        new ProviderRequest(
                                target.model(),
                                target.effort(),
                                ratingSystem(call),
                                turns(RatingPrompt.batch(call, json), call.corrections()),
                                new ReplyTool(
                                        SUBMIT_RATING,
                                        "Submit the rating or the rejection of every vacancy of the batch",
                                        AnswerWords.offeringMarks(
                                                ratingSchema,
                                                "ratings",
                                                call.batch().criteria().criteria()),
                                        target.ratingForcedToolChoice()),
                                null,
                                AnswerLimit.tokens(
                                        target.thinksOnlyToRate() ? THINKING_RATING_MAX_TOKENS : RATING_MAX_TOKENS,
                                        target.effort()),
                                target.cancel(),
                                null));
        JsonNode input = reply.toolInput();
        if (input == null) {
            return malformedRating(notCalled(reply, SUBMIT_RATING), reply, reply.text());
        }
        String answer = json.writeValueAsString(input);
        try {
            RatingAnswer.Read read = json.treeToValue(input, RatingAnswer.class)
                    .submissions(json, call.batch().criteria().criteria(), call.language());
            AnswerParts<RatingSubmission> parts = read.parts();
            return new RatingReply.Answered(
                    parts.valid(),
                    reply.usage(),
                    answer,
                    invalid(SUBMIT_RATING, parts),
                    read.unquoted(),
                    read.trimmed(),
                    reply.stopReason(),
                    parts.unnamed().size());
        } catch (JacksonException e) {
            return malformedRating(notInSchema(SUBMIT_RATING, e), reply, answer);
        }
    }

    private List<SystemBlock> ratingSystem(RatingCall call) {
        SystemBlock guide = new SystemBlock(call.guide(), false);
        SystemBlock criteria = new SystemBlock(RatingPrompt.criteria(call, json), true);
        return call.target().thinksOnlyToRate()
                ? List.of(guide, new SystemBlock(RatingPrompt.PLAIN_BREACH, false), criteria)
                : List.of(guide, criteria);
    }

    /**
     * The model searches and ends with a call of the tool; it is asked, not made, to call it, since a model made to
     * call a tool cannot search first. A correction rewrites what the model gave and searches no more.
     */
    @Override
    public BriefReply brief(BriefCall call) {
        ModelTarget target = call.target();
        boolean searches = call.corrections().isEmpty();
        ProviderReply reply = clients.client(target.provider())
                .send(
                        target.access(),
                        new ProviderRequest(
                                target.model(),
                                target.effort(),
                                List.of(new SystemBlock(call.guide(), true)),
                                turns(BriefPrompt.company(call, json), call.corrections()),
                                new ReplyTool(
                                        SAVE_BRIEF,
                                        "Save the brief of the company",
                                        briefSchema,
                                        !searches && target.forcedToolChoice()),
                                searches ? BRIEF_SEARCHES : null,
                                AnswerLimit.tokens(BRIEF_MAX_TOKENS, target.effort()),
                                target.cancel(),
                                null));
        JsonNode input = reply.toolInput();
        if (input == null) {
            return new BriefReply.NotWritten(notCalled(reply, SAVE_BRIEF), reply.usage());
        }
        try {
            BriefUpdate brief = json.treeToValue(input, BriefAnswer.class).toUpdate();
            if (LanguageCheck.isClearlyNotIn(brief.text(), call.language())) {
                return new BriefReply.Refused(
                        json.writeValueAsString(input),
                        foreignBrief(call.language()),
                        reply.usage(),
                        reply.pages(),
                        reply.searchSuggestions());
            }
            return new BriefReply.Written(brief.withSearch(reply.pages(), reply.searchSuggestions()), reply.usage());
        } catch (MalformedReplyException e) {
            return new BriefReply.NotWritten(String.valueOf(e.getMessage()), reply.usage());
        } catch (JacksonException e) {
            return new BriefReply.NotWritten(notInSchema(SAVE_BRIEF, e), reply.usage());
        }
    }

    private static String foreignBrief(MainLanguage language) {
        String name = language.englishName();
        return "The brief is not written in " + name + ", the user's language. Write its text and findings in " + name
                + ", keeping the facts, sources and months; do not search again";
    }

    @Override
    public TranslationReply translate(TranslationCall call) {
        ModelTarget target = call.target();
        ProviderReply reply = clients.client(target.provider())
                .send(
                        target.access(),
                        new ProviderRequest(
                                target.model(),
                                target.effort(),
                                List.of(new SystemBlock(call.guide(), true)),
                                List.of(new ProviderTurn(ProviderTurn.Role.USER, TranslationPrompt.text(call))),
                                new ReplyTool(
                                        SAVE_TRANSLATION,
                                        "Save the translation of the text of the vacancy",
                                        translationSchema,
                                        target.forcedToolChoice()),
                                null,
                                AnswerLimit.tokens(TRANSLATION_MAX_TOKENS, target.effort()),
                                target.cancel(),
                                null));
        JsonNode input = reply.toolInput();
        if (input == null) {
            return new TranslationReply.NotTranslated(notCalled(reply, SAVE_TRANSLATION), reply.usage());
        }
        try {
            TranslationAnswer answer = json.treeToValue(input, TranslationAnswer.class);
            return new TranslationReply.Translated(answer.source(), answer.text(), reply.usage());
        } catch (MalformedReplyException e) {
            return new TranslationReply.NotTranslated(String.valueOf(e.getMessage()), reply.usage());
        } catch (JacksonException e) {
            return new TranslationReply.NotTranslated(notInSchema(SAVE_TRANSLATION, e), reply.usage());
        }
    }

    private static RatingReply malformedRating(String problem, ProviderReply reply, String answer) {
        warnMalformed(SUBMIT_RATING, problem, answer);
        return new RatingReply.Malformed(problem, reply.usage(), answer, reply.stopReason());
    }

    private static FilterReply malformedFilter(String problem, ProviderReply reply, String answer) {
        warnMalformed(SUBMIT_FILTER, problem, answer);
        return new FilterReply.Malformed(problem, reply.usage(), answer, reply.stopReason());
    }

    private static void warnMalformed(String tool, String problem, String answer) {
        log.warn("The answer of the model by {} is not taken: {}; answer: {}", tool, problem, answer);
    }

    /** The items not in shape, each logged with the item, as are those that do not say what they are about. */
    private List<InvalidPart> invalid(String tool, AnswerParts<?> parts) {
        parts.unnamed()
                .forEach(item -> log.warn(
                        "A part of the answer of the model by {} names nothing it is about and is dropped: {}",
                        tool,
                        json.writeValueAsString(item)));
        return parts.invalid().stream()
                .map(slip -> {
                    log.warn(
                            "A part of the answer of the model by {} is not taken: {}; part: {}",
                            tool,
                            slip.problem(),
                            json.writeValueAsString(slip.item()));
                    return new InvalidPart(slip.id(), slip.problem());
                })
                .toList();
    }

    static String notCalled(ProviderReply reply, String tool) {
        return "You ended your turn (" + reply.stopReason() + ") without calling the tool " + tool;
    }

    static String notInSchema(String tool, JacksonException e) {
        return "The answer does not follow the schema of " + tool + ": " + e.getOriginalMessage();
    }

    @Override
    public FilterReply filter(FilterCall call) {
        ModelTarget target = call.target();
        ProviderReply reply = clients.client(target.provider())
                .send(
                        target.access(),
                        new ProviderRequest(
                                target.model(),
                                target.effort(),
                                List.of(
                                        new SystemBlock(call.guide(), false),
                                        new SystemBlock(FilterPrompt.criteria(call, json), true)),
                                turns(FilterPrompt.batch(call.batch(), json), call.corrections()),
                                new ReplyTool(
                                        SUBMIT_FILTER,
                                        "Submit the verdicts on the vacancies of the batch and the answers on its places",
                                        FilterSchema.of(filterSchema, call.batch()),
                                        target.forcedToolChoice()),
                                null,
                                AnswerLimit.tokens(FILTER_MAX_TOKENS, target.effort()),
                                target.cancel(),
                                null));
        return read(reply, call.batch().criteria().criteria());
    }

    @Override
    public RejectionCheckReply checkRejections(RejectionCheckCall call) {
        ModelTarget target = call.target();
        ProviderReply reply = clients.client(target.provider())
                .send(
                        target.access(),
                        new ProviderRequest(
                                target.model(),
                                target.effort(),
                                List.of(
                                        new SystemBlock(call.guide(), false),
                                        new SystemBlock(FilterCheckPrompt.notes(call, json), true)),
                                turns(FilterCheckPrompt.claims(call, json), call.corrections()),
                                new ReplyTool(
                                        SUBMIT_FILTER_CHECK,
                                        "Submit the answer on every claim",
                                        filterCheckSchema,
                                        target.forcedToolChoice()),
                                null,
                                AnswerLimit.tokens(FILTER_CHECK_MAX_TOKENS, target.effort()),
                                target.cancel(),
                                null));
        JsonNode input = reply.toolInput();
        if (input == null) {
            return malformedCheck(notCalled(reply, SUBMIT_FILTER_CHECK), reply, reply.text());
        }
        String answer = json.writeValueAsString(input);
        try {
            AnswerParts<ClaimAnswer> parts =
                    json.treeToValue(input, FilterCheckAnswer.class).answers(json);
            return new RejectionCheckReply.Answered(
                    parts.valid(), reply.usage(), answer, invalid(SUBMIT_FILTER_CHECK, parts), reply.stopReason());
        } catch (JacksonException e) {
            return malformedCheck(notInSchema(SUBMIT_FILTER_CHECK, e), reply, answer);
        }
    }

    private static RejectionCheckReply malformedCheck(String problem, ProviderReply reply, String answer) {
        warnMalformed(SUBMIT_FILTER_CHECK, problem, answer);
        return new RejectionCheckReply.Malformed(problem, reply.usage(), answer, reply.stopReason());
    }

    @Override
    public CardReply screenCards(CardCall call) {
        ModelTarget target = call.target();
        ProviderReply reply = clients.client(target.provider())
                .send(
                        target.access(),
                        new ProviderRequest(
                                target.model(),
                                target.effort(),
                                List.of(
                                        new SystemBlock(call.guide(), false),
                                        new SystemBlock(CardPrompt.criteria(call, json), true)),
                                turns(CardPrompt.cards(call, json), call.corrections()),
                                new ReplyTool(
                                        SUBMIT_CARD_CHECK,
                                        "Submit the verdict on every card of the list",
                                        cardSchema,
                                        target.forcedToolChoice()),
                                null,
                                AnswerLimit.tokens(CARD_MAX_TOKENS, target.effort()),
                                target.cancel(),
                                call.timeout()));
        JsonNode input = reply.toolInput();
        if (input == null) {
            return malformedCards(notCalled(reply, SUBMIT_CARD_CHECK), reply, reply.text());
        }
        String answer = json.writeValueAsString(input);
        try {
            AnswerParts<CardSubmission> parts =
                    json.treeToValue(input, CardAnswer.class).submissions(json);
            return new CardReply.Answered(
                    parts.valid(),
                    reply.usage(),
                    answer,
                    invalid(SUBMIT_CARD_CHECK, parts),
                    reply.stopReason(),
                    parts.unnamed().size());
        } catch (JacksonException e) {
            return malformedCards(notInSchema(SUBMIT_CARD_CHECK, e), reply, answer);
        }
    }

    private static CardReply malformedCards(String problem, ProviderReply reply, String answer) {
        warnMalformed(SUBMIT_CARD_CHECK, problem, answer);
        return new CardReply.Malformed(problem, reply.usage(), answer, reply.stopReason());
    }

    private FilterReply read(ProviderReply reply, Criteria criteria) {
        JsonNode input = reply.toolInput();
        if (input == null) {
            return malformedFilter(notCalled(reply, SUBMIT_FILTER), reply, reply.text());
        }
        String answer = json.writeValueAsString(input);
        try {
            FilterAnswer parsed = json.treeToValue(input, FilterAnswer.class);
            AnswerParts<FilterSubmission> verdicts = parsed.submissions(json, criteria);
            AnswerParts<SpellingAnswer> places = parsed.answers(json);
            return new FilterReply.Answered(
                    verdicts.valid(),
                    places.valid(),
                    reply.usage(),
                    answer,
                    invalid(SUBMIT_FILTER, verdicts),
                    invalid(SUBMIT_FILTER, places),
                    reply.stopReason(),
                    verdicts.unnamed().size());
        } catch (JacksonException e) {
            return malformedFilter(notInSchema(SUBMIT_FILTER, e), reply, answer);
        }
    }

    /**
     * The batch, then each earlier answer and why it was not taken. An answer goes back as the text of the model's
     * turn, so that every provider takes it the same way. When the server kept a part of it, the model is asked for the
     * rest alone.
     */
    static List<ProviderTurn> turns(String batch, List<ModelCorrection> corrections) {
        List<ProviderTurn> turns = new ArrayList<>();
        turns.add(new ProviderTurn(ProviderTurn.Role.USER, batch));
        for (ModelCorrection correction : corrections) {
            turns.add(new ProviderTurn(
                    ProviderTurn.Role.ASSISTANT, correction.answer().isBlank() ? "(no answer)" : correction.answer()));
            turns.add(new ProviderTurn(ProviderTurn.Role.USER, request(correction)));
        }
        return turns;
    }

    private static String request(ModelCorrection correction) {
        String only = correction.only();
        if (only == null) {
            return "The server did not take this answer: " + correction.problem()
                    + "\nCall the tool again with the whole answer corrected.";
        }
        return "The server did not take a part of the answer: " + correction.problem()
                + "\nEverything else is stored. Call the tool again with only " + only
                + ", and leave out all the others; a list with nothing to correct is empty.";
    }

    static JsonNode schema(JsonMapper json, String tool) {
        ClassPathResource resource = new ClassPathResource("model/reply/" + tool + ".json");
        try (InputStream in = resource.getInputStream()) {
            return json.readTree(in);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read the schema of " + tool, e);
        }
    }
}
