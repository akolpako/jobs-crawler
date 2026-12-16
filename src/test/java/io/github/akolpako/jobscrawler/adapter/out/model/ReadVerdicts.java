package io.github.akolpako.jobscrawler.adapter.out.model;

import io.github.akolpako.jobscrawler.application.port.out.evaluation.FilterCall;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.FilterReply;
import java.util.List;
import tools.jackson.databind.json.JsonMapper;

/** As {@link ReadRatings} for the verdicts of the hard rules. */
public final class ReadVerdicts {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private ReadVerdicts() {}

    public static FilterReply read(FilterCall call, String toolInput) {
        RecordingClient client = new RecordingClient();
        client.answers(JSON.readTree(toolInput));
        return new ModelEvaluation(new ProviderClients(List.of(client)), JSON).filter(call);
    }
}
