package io.github.akolpako.jobscrawler;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.jayway.jsonpath.JsonPath;
import com.sun.net.httpserver.HttpServer;
import io.github.akolpako.jobscrawler.adapter.out.mongo.secret.SecretProperties;
import io.github.akolpako.jobscrawler.application.port.out.place.TownFileSource;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ProxySelector;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

class E2eServerTest {

    private static final String RESERVED_HOST = "192.0.2.1";
    private static final String LOOPBACK_ANSWER = "loopback answered";

    private static ProxySelector selectorBefore;
    private static RecordingDeadEnd deadEnd;
    private static HttpServer loopback;
    private static ConfigurableApplicationContext server;

    @BeforeAll
    static void startServer() throws IOException {
        selectorBefore = ProxySelector.getDefault();
        deadEnd = new RecordingDeadEnd();
        loopback = loopbackAnswering(LOOPBACK_ANSWER);
        server = E2eServer.start(
                deadEnd.address(),
                "--server.port=0",
                "--jobs.preset=presets/example",
                "--jobs.places.towns=https://" + RESERVED_HOST + "/{country}.zip");
    }

    @AfterAll
    static void stopServer() throws IOException {
        server.close();
        loopback.stop(0);
        deadEnd.close();
        ProxySelector.setDefault(selectorBefore);
    }

    @BeforeEach
    void forgetRequests() {
        deadEnd.requests.clear();
    }

    @ParameterizedTest
    @CsvSource({"https://192.0.2.1/jobs, CONNECT 192.0.2.1:443 ", "http://192.0.2.1/jobs, GET http://192.0.2.1/jobs "})
    void restClient_outsideTheMachine_endsAtTheDeadEnd(String url, String requestLine) throws InterruptedException {
        RestClient client = server.getBean(RestClient.Builder.class).build();

        assertThatThrownBy(() -> client.get().uri(url).retrieve().toBodilessEntity())
                .isInstanceOf(ResourceAccessException.class);
        assertThat(deadEnd.nextRequest()).startsWith(requestLine);
    }

    @Test
    void townFiles_outsideTheMachine_endAtTheDeadEnd() throws InterruptedException {
        TownFileSource towns = server.getBean(TownFileSource.class);

        assertThatThrownBy(() -> towns.open("ch"))
                .isInstanceOf(IOException.class)
                .hasMessageStartingWith(RESERVED_HOST + " did not answer");
        assertThat(deadEnd.nextRequest()).startsWith("CONNECT " + RESERVED_HOST + ":443 ");
    }

    @ParameterizedTest
    @ValueSource(strings = {"127.0.0.1", "localhost"})
    void restClient_loopback_goesDirect(String host) {
        RestClient client = server.getBean(RestClient.Builder.class).build();

        String answer = client.get()
                .uri("http://" + host + ":" + loopback.getAddress().getPort() + "/")
                .retrieve()
                .body(String.class);

        assertThat(answer).isEqualTo(LOOPBACK_ANSWER);
        assertThat(deadEnd.requests).isEmpty();
    }

    @Test
    void resetEmpty_afterReset_leavesNoSettingsAndAsksForOnboarding() {
        RestClient client = local();
        client.post().uri("/e2e/reset").retrieve().toBodilessEntity();

        client.post().uri("/e2e/reset-empty").retrieve().toBodilessEntity();

        assertThat(statusOf(client, "/api/settings")).isEqualTo(404);
        assertThat(client.get().uri("/api/onboarding").retrieve().body(String.class))
                .contains("\"needed\":true");
    }

    @Test
    void resetEmpty_afterReset_keepsTheDefaultSourcesSwitchedOff() {
        RestClient client = local();

        client.post().uri("/e2e/reset-empty").retrieve().toBodilessEntity();

        assertThat(client.get().uri("/api/sources").retrieve().body(String.class))
                .contains("\"adapter\":true")
                .doesNotContain("\"enabled\":true");
    }

    @Test
    void reset_afterResetEmpty_bringsThePresetBack() {
        RestClient client = local();
        client.post().uri("/e2e/reset-empty").retrieve().toBodilessEntity();

        client.post().uri("/e2e/reset").retrieve().toBodilessEntity();

        assertThat(statusOf(client, "/api/settings")).isEqualTo(200);
        assertThat(client.get().uri("/api/onboarding").retrieve().body(String.class))
                .contains("\"needed\":false");
    }

    @Test
    void readme_afterReset_showsRatedVacanciesAndApplications() {
        RestClient client = local();

        client.post().uri("/e2e/readme").retrieve().toBodilessEntity();

        String stats = client.get().uri("/api/applications").retrieve().body(String.class);
        assertThat(JsonPath.<Integer>read(stats, "$.total")).isEqualTo(5);
    }

    @Test
    void waitingRun_afterReset_waitsAfterTwoRefusals() {
        RestClient client = local();
        client.post().uri("/e2e/reset").retrieve().toBodilessEntity();

        client.post().uri("/e2e/waiting-run").retrieve().toBodilessEntity();

        String launches = client.get().uri("/api/runs?stage=collect").retrieve().body(String.class);
        String id = JsonPath.read(launches, "$.items[0].runs[0].id");
        String requests =
                client.get().uri("/api/runs/" + id + "/requests").retrieve().body(String.class);
        assertThat(JsonPath.<String>read(requests, "$.next.reason")).isEqualTo("throttled");
        assertThat(JsonPath.<Integer>read(requests, "$.next.secondsLeft")).isBetween(1, 120);
        assertThat(JsonPath.<Integer>read(requests, "$.next.pauseSeconds")).isEqualTo(120);
        assertThat(JsonPath.<List<String>>read(requests, "$.requests.items[*].outcome"))
                .containsExactly("throttled", "throttled", "ok");
    }

    @Test
    void settings_ofTheStand_sayItRunsTheScheduleItDoesNotHave() {
        RestClient client = local();
        client.post().uri("/e2e/reset").retrieve().toBodilessEntity();

        String settings = client.get().uri("/api/settings").retrieve().body(String.class);

        assertThat(JsonPath.<Boolean>read(settings, "$.scheduleRuns")).isTrue();
        assertThat(server.getBeanNamesForAnnotation(EnableScheduling.class)).isEmpty();
    }

    @Test
    void masterKey_ofTheStand_staysInTheTemporaryFolder() {
        Path file = server.getBean(SecretProperties.class).file();

        assertThat(file).startsWithRaw(Path.of(System.getProperty("java.io.tmpdir")));
    }

    private static RestClient local() {
        return RestClient.builder()
                .baseUrl("http://localhost:" + server.getEnvironment().getProperty("local.server.port"))
                .build();
    }

    private static int statusOf(RestClient client, String path) {
        return client.get()
                .uri(path)
                .exchange((request, response) -> response.getStatusCode().value());
    }

    private static HttpServer loopbackAnswering(String text) throws IOException {
        HttpServer http = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        byte[] body = text.getBytes(StandardCharsets.UTF_8);
        http.createContext("/", exchange -> {
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        http.start();
        return http;
    }

    private static final class RecordingDeadEnd implements AutoCloseable {

        private final ServerSocket socket;
        private final BlockingQueue<String> requests = new LinkedBlockingQueue<>();

        RecordingDeadEnd() throws IOException {
            socket = new ServerSocket(0, 50, InetAddress.getLoopbackAddress());
            Thread.ofPlatform().daemon().name("dead-end").start(this::recordUntilClosed);
        }

        InetSocketAddress address() {
            return new InetSocketAddress(InetAddress.getLoopbackAddress(), socket.getLocalPort());
        }

        String nextRequest() throws InterruptedException {
            String line = requests.poll(10, TimeUnit.SECONDS);
            return line == null ? "nothing reached the dead end" : line;
        }

        private void recordUntilClosed() {
            while (!socket.isClosed()) {
                try (Socket connection = socket.accept()) {
                    BufferedReader reader = new BufferedReader(
                            new InputStreamReader(connection.getInputStream(), StandardCharsets.US_ASCII));
                    String line = reader.readLine();
                    requests.add(line == null ? "" : line);
                } catch (IOException e) {
                    if (!socket.isClosed()) {
                        throw new UncheckedIOException(e);
                    }
                }
            }
        }

        @Override
        public void close() throws IOException {
            socket.close();
        }
    }
}
