package io.github.akolpako.jobscrawler.adapter.out.model;

import io.github.akolpako.jobscrawler.application.port.out.evaluation.EvaluationModel;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.FilterCall;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.FilterReply;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelCorrection;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelTarget;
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

    /** The most tokens of a filter answer; ten verdicts with quotes and ten places come to about a thousand. */
    static final int FILTER_MAX_TOKENS = 4_000;

    private final ProviderClients clients;
    private final JsonMapper json;
    private final JsonNode filterSchema;

    ModelEvaluation(ProviderClients clients, JsonMapper json) {
        this.clients = clients;
        this.json = json;
        this.filterSchema = schema(json, SUBMIT_FILTER);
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
                                FILTER_MAX_TOKENS));
        return read(reply);
    }

    private FilterReply read(ProviderReply reply) {
        JsonNode input = reply.toolInput();
        if (input == null) {
            return new FilterReply.Malformed(
                    "You ended your turn (" + reply.stopReason() + ") without calling the tool " + SUBMIT_FILTER,
                    reply.usage(),
                    reply.text());
        }
        String answer = json.writeValueAsString(input);
        try {
            FilterAnswer parsed = json.treeToValue(input, FilterAnswer.class);
            return new FilterReply.Answered(parsed.submissions(), parsed.answers(), reply.usage(), answer);
        } catch (MalformedReplyException e) {
            return new FilterReply.Malformed(String.valueOf(e.getMessage()), reply.usage(), answer);
        } catch (JacksonException e) {
            return new FilterReply.Malformed(
                    "The answer does not follow the schema of " + SUBMIT_FILTER + ": " + e.getOriginalMessage(),
                    reply.usage(),
                    answer);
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
