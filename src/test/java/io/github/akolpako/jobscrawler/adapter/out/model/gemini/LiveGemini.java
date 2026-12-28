package io.github.akolpako.jobscrawler.adapter.out.model.gemini;

import java.time.Clock;
import org.springframework.boot.http.client.HttpClientSettings;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;

/** A client of the real Google Gemini API, for measurements that a developer runs by hand with a key of their own. */
public final class LiveGemini {

    private LiveGemini() {}

    public static GeminiClient client(JsonMapper json) {
        return new GeminiClient(
                RestClient.builder(),
                HttpClientSettings.defaults(),
                new GeminiProperties(null, null, null, null),
                json,
                Clock.systemUTC());
    }
}
