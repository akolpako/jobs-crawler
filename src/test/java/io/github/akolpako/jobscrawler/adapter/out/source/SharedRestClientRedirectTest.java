package io.github.akolpako.jobscrawler.adapter.out.source;

import static org.assertj.core.api.Assertions.assertThat;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.http.client.autoconfigure.HttpClientAutoConfiguration;
import org.springframework.boot.http.client.autoconfigure.imperative.ImperativeHttpClientAutoConfiguration;
import org.springframework.boot.restclient.autoconfigure.RestClientAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.web.client.RestClient;

@SpringBootTest(classes = SharedRestClientRedirectTest.HttpClientOfTheApplication.class)
class SharedRestClientRedirectTest {

    @Autowired
    private RestClient.Builder builder;

    private final List<String> asked = new ArrayList<>();
    private HttpServer server;

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", this::redirectToTarget);
        server.start();
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    @Test
    void get_redirect_isAnsweredAndNotFollowed() {
        String start = "http://" + server.getAddress().getHostString() + ":"
                + server.getAddress().getPort() + "/start";

        HttpStatusCode status =
                builder.build().get().uri(start).exchange((request, response) -> response.getStatusCode());

        assertThat(status).isEqualTo(HttpStatus.FOUND);
        assertThat(asked).containsExactly("/start");
    }

    private void redirectToTarget(HttpExchange exchange) throws IOException {
        asked.add(exchange.getRequestURI().getPath());
        exchange.getResponseHeaders().add(HttpHeaders.LOCATION, "/target");
        exchange.sendResponseHeaders(HttpStatus.FOUND.value(), -1);
        exchange.close();
    }

    @Configuration(proxyBeanMethods = false)
    @ImportAutoConfiguration({
        HttpClientAutoConfiguration.class,
        ImperativeHttpClientAutoConfiguration.class,
        RestClientAutoConfiguration.class
    })
    static class HttpClientOfTheApplication {}
}
