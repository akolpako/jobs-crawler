package io.github.akolpako.jobscrawler.adapter.out.model;

import io.github.akolpako.jobscrawler.application.port.out.evaluation.BriefCall;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.BriefReply;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.EvaluationModel;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.FilterCall;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.FilterReply;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelCorrection;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelTarget;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.RatingCall;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.RatingReply;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.TranslationCall;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.TranslationReply;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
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

    static final String SUBMIT_FILTER = "submit_filter";
    static final String SUBMIT_RATING = "submit_rating";
    static final String SAVE_BRIEF = "save_brief";
    static final String SAVE_TRANSLATION = "save_translation";

    /** The most tokens of a filter answer; ten verdicts with quotes and ten places come to about a thousand. */
    static final int FILTER_MAX_TOKENS = 4_000;

    /** The most tokens of a rating answer; a batch keeps a company together, so it may hold more than ten. */
    static final int RATING_MAX_TOKENS = 8_000;

    /** The most tokens of a brief besides what the searches bring in. */
    static final int BRIEF_MAX_TOKENS = 4_000;

    /** The most web searches of one brief. */
    static final int BRIEF_SEARCHES = 3;

    /** The most tokens of a translation; a long vacancy text comes to about four thousand. */
    static final int TRANSLATION_MAX_TOKENS = 6_000;

    private final ProviderClients clients;
    private final JsonMapper json;
    private final JsonNode filterSchema;
    private final JsonNode ratingSchema;
    private final JsonNode briefSchema;
    private final JsonNode translationSchema;

    ModelEvaluation(ProviderClients clients, JsonMapper json) {
        this.clients = clients;
        this.json = json;
        this.filterSchema = schema(json, SUBMIT_FILTER);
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
                        target.key(),
                        new ProviderRequest(
                                target.model(),
                                List.of(
                                        new SystemBlock(call.guide(), false),
                                        new SystemBlock(RatingPrompt.criteria(call, json), true)),
                                turns(RatingPrompt.batch(call, json), call.corrections()),
                                new ReplyTool(
                                        SUBMIT_RATING,
                                        "Submit the rating or the rejection of every vacancy of the batch",
                                        ratingSchema,
                                        target.forcedToolChoice()),
                                null,
                                RATING_MAX_TOKENS,
                                target.cancel()));
        JsonNode input = reply.toolInput();
        if (input == null) {
            return new RatingReply.Malformed(notCalled(reply, SUBMIT_RATING), reply.usage(), reply.text());
        }
        String answer = json.writeValueAsString(input);
        try {
            return new RatingReply.Answered(
                    json.treeToValue(input, RatingAnswer.class).submissions(), reply.usage(), answer);
        } catch (MalformedReplyException e) {
            return new RatingReply.Malformed(String.valueOf(e.getMessage()), reply.usage(), answer);
        } catch (JacksonException e) {
            return new RatingReply.Malformed(notInSchema(SUBMIT_RATING, e), reply.usage(), answer);
        }
    }

    /**
     * The model searches and ends with a call of the tool; it is asked, not made, to call it, since a model made to
     * call a tool cannot search first.
     */
    @Override
    public BriefReply brief(BriefCall call) {
        ModelTarget target = call.target();
        ProviderReply reply = clients.client(target.provider())
                .send(
                        target.key(),
                        new ProviderRequest(
                                target.model(),
                                List.of(new SystemBlock(call.guide(), true)),
                                List.of(new ProviderTurn(ProviderTurn.Role.USER, BriefPrompt.company(call, json))),
                                new ReplyTool(SAVE_BRIEF, "Save the brief of the company", briefSchema, false),
                                BRIEF_SEARCHES,
                                BRIEF_MAX_TOKENS,
                                target.cancel()));
        JsonNode input = reply.toolInput();
        if (input == null) {
            return new BriefReply.NotWritten(notCalled(reply, SAVE_BRIEF), reply.usage());
        }
        try {
            return new BriefReply.Written(
                    json.treeToValue(input, BriefAnswer.class).toUpdate(), reply.usage());
        } catch (MalformedReplyException e) {
            return new BriefReply.NotWritten(String.valueOf(e.getMessage()), reply.usage());
        } catch (JacksonException e) {
            return new BriefReply.NotWritten(notInSchema(SAVE_BRIEF, e), reply.usage());
        }
    }

    @Override
    public TranslationReply translate(TranslationCall call) {
        ModelTarget target = call.target();
        ProviderReply reply = clients.client(target.provider())
                .send(
                        target.key(),
                        new ProviderRequest(
                                target.model(),
                                List.of(new SystemBlock(call.guide(), true)),
                                List.of(new ProviderTurn(ProviderTurn.Role.USER, TranslationPrompt.text(call))),
                                new ReplyTool(
                                        SAVE_TRANSLATION,
                                        "Save the translation of the text of the vacancy",
                                        translationSchema,
                                        target.forcedToolChoice()),
                                null,
                                TRANSLATION_MAX_TOKENS,
                                target.cancel()));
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

    private static String notCalled(ProviderReply reply, String tool) {
        return "You ended your turn (" + reply.stopReason() + ") without calling the tool " + tool;
    }

    private static String notInSchema(String tool, JacksonException e) {
        return "The answer does not follow the schema of " + tool + ": " + e.getOriginalMessage();
    }

    @Override
    public FilterReply filter(FilterCall call) {
        ModelTarget target = call.target();
        ProviderReply reply = clients.client(target.provider())
                .send(
                        target.key(),
                        new ProviderRequest(
                                target.model(),
                                List.of(
                                        new SystemBlock(call.guide(), false),
                                        new SystemBlock(FilterPrompt.criteria(call, json), true)),
                                turns(FilterPrompt.batch(call.batch(), json), call.corrections()),
                                new ReplyTool(
                                        SUBMIT_FILTER,
                                        "Submit the verdicts on the vacancies of the batch and the answers on its places",
                                        filterSchema,
                                        target.forcedToolChoice()),
                                null,
                                FILTER_MAX_TOKENS,
                                target.cancel()));
        return read(reply);
    }

    private FilterReply read(ProviderReply reply) {
        JsonNode input = reply.toolInput();
        if (input == null) {
            return new FilterReply.Malformed(notCalled(reply, SUBMIT_FILTER), reply.usage(), reply.text());
        }
        String answer = json.writeValueAsString(input);
        try {
            FilterAnswer parsed = json.treeToValue(input, FilterAnswer.class);
            return new FilterReply.Answered(parsed.submissions(), parsed.answers(), reply.usage(), answer);
        } catch (MalformedReplyException e) {
            return new FilterReply.Malformed(String.valueOf(e.getMessage()), reply.usage(), answer);
        } catch (JacksonException e) {
            return new FilterReply.Malformed(notInSchema(SUBMIT_FILTER, e), reply.usage(), answer);
        }
    }

    /**
     * The batch, then each earlier answer and why it was not taken. An answer goes back as the text of the model's
     * turn, so that every provider takes it the same way.
     */
    private static List<ProviderTurn> turns(String batch, List<ModelCorrection> corrections) {
        List<ProviderTurn> turns = new ArrayList<>();
        turns.add(new ProviderTurn(ProviderTurn.Role.USER, batch));
        for (ModelCorrection correction : corrections) {
            turns.add(new ProviderTurn(
                    ProviderTurn.Role.ASSISTANT, correction.answer().isBlank() ? "(no answer)" : correction.answer()));
            turns.add(new ProviderTurn(
                    ProviderTurn.Role.USER,
                    "The server did not take this answer: " + correction.problem()
                            + "\nCall the tool again with the whole answer corrected."));
        }
        return turns;
    }

    private static JsonNode schema(JsonMapper json, String tool) {
        ClassPathResource resource = new ClassPathResource("model/reply/" + tool + ".json");
        try (InputStream in = resource.getInputStream()) {
            return json.readTree(in);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read the schema of " + tool, e);
        }
    }
}
