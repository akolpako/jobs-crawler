package io.github.akolpako.jobscrawler.adapter.out.model.http;

import java.net.URI;
import java.time.Duration;
import java.util.function.Function;
import org.springframework.boot.http.client.ClientHttpRequestFactoryBuilder;
import org.springframework.boot.http.client.HttpClientSettings;
import org.springframework.web.client.RestClient;

/**
 * The clients of one provider, cloned from the shared builder with their own timeouts and without any interceptor
 * that could log a request: the key travels in a header.
 *
 * @param usual  waits for an answer as long as the settings say
 * @param within a client that waits no longer than the time given
 */
public record HttpClients(RestClient usual, Function<Duration, RestClient> within) {

    /** @param read how long one attempt waits for an answer; a call with less time left gets that time */
    public static HttpClients to(
            URI address, RestClient.Builder builder, HttpClientSettings settings, Duration connect, Duration read) {
        Function<Duration, RestClient> waiting = timeout -> builder.clone()
                .requestFactory(ClientHttpRequestFactoryBuilder.jdk().build(settings.withTimeouts(connect, timeout)))
                .baseUrl(address.toString())
                .build();
        return new HttpClients(waiting.apply(read), left -> waiting.apply(left.compareTo(read) < 0 ? left : read));
    }

    /** One client for every call, whatever time it has left. */
    public static HttpClients always(RestClient client) {
        return new HttpClients(client, _ -> client);
    }
}
