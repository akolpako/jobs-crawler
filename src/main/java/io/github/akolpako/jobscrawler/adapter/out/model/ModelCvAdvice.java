package io.github.akolpako.jobscrawler.adapter.out.model;

import io.github.akolpako.jobscrawler.application.port.out.cv.CvAdviceModel;
import io.github.akolpako.jobscrawler.application.port.out.cv.CvFitCall;
import io.github.akolpako.jobscrawler.application.port.out.cv.CvFitReply;
import io.github.akolpako.jobscrawler.application.port.out.cv.CvReviewCall;
import io.github.akolpako.jobscrawler.application.port.out.cv.CvReviewReply;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelTarget;
import java.util.List;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * The calls for CV advice in the part every provider shares: the guide and the CV go as system blocks, the CV cached
 * so that calls for several vacancies in a row read it from the cache; the answer is a call of a tool with a strict
 * schema. An answer not in that shape is {@code Malformed}, which the use case hands back for a correction.
 */
@Component
class ModelCvAdvice implements CvAdviceModel {

    static final String SUBMIT_CV_REVIEW = "submit_cv_review";
    static final String SUBMIT_CV_FIT = "submit_cv_fit";

    /**
     * The most tokens of an answer: the model's thinking and the recommendations it writes after it, both counted in
     * the limit. Only used tokens are paid, so the ceiling stands well above a long answer: an answer cut at it is
     * asked again and paid twice.
     */
    static final int MAX_TOKENS = 16_000;

    private final ProviderClients clients;
    private final JsonMapper json;
    private final JsonNode reviewSchema;
    private final JsonNode fitSchema;

    ModelCvAdvice(ProviderClients clients, JsonMapper json) {
        this.clients = clients;
        this.json = json;
        this.reviewSchema = ModelEvaluation.schema(json, SUBMIT_CV_REVIEW);
        this.fitSchema = ModelEvaluation.schema(json, SUBMIT_CV_FIT);
    }

    @Override
    public CvReviewReply review(CvReviewCall call) {
        ProviderReply reply = send(
                call.target(),
                call.guide(),
                call.cvText(),
                ModelEvaluation.turns(CvAdvicePrompt.review(call, json), call.corrections()),
                new ReplyTool(
                        SUBMIT_CV_REVIEW,
                        "Submit the recommendations on the CV",
                        reviewSchema,
                        call.target().forcedToolChoice()));
        JsonNode input = reply.toolInput();
        if (input == null) {
            return new CvReviewReply.Malformed(
                    ModelEvaluation.notCalled(reply, SUBMIT_CV_REVIEW), reply.usage(), reply.text());
        }
        String answer = json.writeValueAsString(input);
        try {
            return new CvReviewReply.Answered(
                    json.treeToValue(input, CvReviewAnswer.class).toDomain(), reply.usage(), answer);
        } catch (MalformedReplyException e) {
            return new CvReviewReply.Malformed(String.valueOf(e.getMessage()), reply.usage(), answer);
        } catch (JacksonException e) {
            return new CvReviewReply.Malformed(ModelEvaluation.notInSchema(SUBMIT_CV_REVIEW, e), reply.usage(), answer);
        }
    }

    @Override
    public CvFitReply fit(CvFitCall call) {
        ProviderReply reply = send(
                call.target(),
                call.guide(),
                call.cvText(),
                ModelEvaluation.turns(CvAdvicePrompt.fit(call, json), call.corrections()),
                new ReplyTool(
                        SUBMIT_CV_FIT,
                        "Submit the keywords of the vacancy and the recommendations on the CV for it",
                        fitSchema,
                        call.target().forcedToolChoice()));
        JsonNode input = reply.toolInput();
        if (input == null) {
            return new CvFitReply.Malformed(
                    ModelEvaluation.notCalled(reply, SUBMIT_CV_FIT), reply.usage(), reply.text());
        }
        String answer = json.writeValueAsString(input);
        try {
            CvFitAnswer parsed = json.treeToValue(input, CvFitAnswer.class);
            return new CvFitReply.Answered(parsed.keywordsOf(), parsed.recommendationsOf(), reply.usage(), answer);
        } catch (MalformedReplyException e) {
            return new CvFitReply.Malformed(String.valueOf(e.getMessage()), reply.usage(), answer);
        } catch (JacksonException e) {
            return new CvFitReply.Malformed(ModelEvaluation.notInSchema(SUBMIT_CV_FIT, e), reply.usage(), answer);
        }
    }

    private ProviderReply send(
            ModelTarget target, String guide, String cvText, List<ProviderTurn> turns, ReplyTool tool) {
        return clients.client(target.provider())
                .send(
                        target.access(),
                        new ProviderRequest(
                                target.model(),
                                target.effort(),
                                List.of(
                                        new SystemBlock(guide, false),
                                        new SystemBlock(CvAdvicePrompt.cv(cvText), true)),
                                turns,
                                tool,
                                null,
                                AnswerLimit.tokens(MAX_TOKENS, target.effort()),
                                target.cancel(),
                                null));
    }
}
