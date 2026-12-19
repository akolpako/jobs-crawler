package io.github.akolpako.jobscrawler.adapter.out.model.anthropic;

import java.time.Clock;
import org.springframework.boot.http.client.HttpClientSettings;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;

/** A client of the real Anthropic API, for regression tests that a developer runs by hand with a key of their own. */
public final class LiveAnthropic {

    private LiveAnthropic() {}

    public static AnthropicClient client(JsonMapper json) {
        return new AnthropicClient(
                RestClient.builder(),
                HttpClientSettings.defaults(),
                new AnthropicProperties(null, null, null, null),
                json,
                Clock.systemUTC());
    }
}
