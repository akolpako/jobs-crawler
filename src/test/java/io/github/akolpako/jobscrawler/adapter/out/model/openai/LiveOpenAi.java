package io.github.akolpako.jobscrawler.adapter.out.model.openai;

import java.time.Clock;
import org.springframework.boot.http.client.HttpClientSettings;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;

/** A client of the real OpenAI API, for measurements that a developer runs by hand with a key of their own. */
public final class LiveOpenAi {

    private LiveOpenAi() {}

    public static OpenAiClient client(JsonMapper json) {
        return new OpenAiClient(
                RestClient.builder(),
                HttpClientSettings.defaults(),
                new OpenAiProperties(null, null, null, null),
                json,
                Clock.systemUTC());
    }
}
