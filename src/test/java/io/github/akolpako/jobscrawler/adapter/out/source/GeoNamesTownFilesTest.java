package io.github.akolpako.jobscrawler.adapter.out.source;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.DefaultResourceLoader;

class GeoNamesTownFilesTest {

    private static final byte[] BODY = "a zipped file".getBytes(StandardCharsets.UTF_8);

    private HttpServer server;

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        answer("/CH.zip", 200, BODY.length);
        answer("/DE.zip", 200, BODY.length * 2);
        answer("/ES.zip", 503, BODY.length);
        server.start();
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    private void answer(String path, int status, int announced) {
        server.createContext(path, exchange -> {
            exchange.sendResponseHeaders(status, announced);
            exchange.getResponseBody().write(BODY);
            exchange.close();
        });
    }

    private GeoNamesTownFiles files() {
        String address = "http://localhost:" + server.getAddress().getPort() + "/{country}.zip";
        return new GeoNamesTownFiles(new TownFileProperties(address), new DefaultResourceLoader());
    }

    private byte[] read(String country) throws IOException {
        try (InputStream file = files().open(country)) {
            return file.readAllBytes();
        }
    }

    @Test
    void open_wholeFile_isRead() throws IOException {
        assertThat(read("CH")).isEqualTo(BODY);
    }

    @Test
    void open_downloadBrokenOff_fails() {
        assertThatThrownBy(() -> files().open("DE"))
                .isInstanceOf(IOException.class)
                .hasMessageStartingWith("localhost did not answer");
    }

    @Test
    void open_errorStatus_fails() {
        assertThatThrownBy(() -> files().open("ES"))
                .isInstanceOf(IOException.class)
                .hasMessage("localhost answered 503");
    }
}
