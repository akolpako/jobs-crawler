package io.github.akolpako.jobscrawler.adapter.out.model;

import io.github.akolpako.jobscrawler.application.port.out.evaluation.RatingCall;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.RatingReply;
import java.util.List;
import tools.jackson.databind.json.JsonMapper;

/** Scripted tool input of a provider as the real model adapter reads it, for a run of the built-in evaluation. */
public final class ReadRatings {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private ReadRatings() {}

    public static RatingReply read(RatingCall call, String toolInput) {
        RecordingClient client = new RecordingClient();
        client.answers(JSON.readTree(toolInput));
        return new ModelEvaluation(new ProviderClients(List.of(client)), JSON).rate(call);
    }
}
