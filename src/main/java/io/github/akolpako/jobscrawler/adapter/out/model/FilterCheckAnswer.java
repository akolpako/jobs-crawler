package io.github.akolpako.jobscrawler.adapter.out.model;

import io.github.akolpako.jobscrawler.application.port.out.evaluation.ClaimAnswer;
import java.util.List;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** The input of the tool {@code submit_filter_check}. */
record FilterCheckAnswer(@Nullable List<JsonNode> claims) {

    /** The answers claim by claim; one not in shape fails only its own claim. */
    AnswerParts<ClaimAnswer> answers(JsonMapper json) {
        return AnswerParts.read(
                claims,
                AnswerParts.Subject.CLAIM,
                item -> json.treeToValue(item, ClaimJson.class).toAnswer());
    }

    record ClaimJson(
            @Nullable String claim,
            @Nullable String states,
            @Nullable String failCase,
            @Nullable String breaks) {

        ClaimAnswer toAnswer() {
            return new ClaimAnswer(
                    ReplyFields.required(claim, "claim"),
                    ReplyFields.required(states, "states"),
                    ReplyFields.required(failCase, "failCase"),
                    ReplyFields.parse(ClaimAnswer.Breaks.class, ReplyFields.required(breaks, "breaks")));
        }
    }
}
