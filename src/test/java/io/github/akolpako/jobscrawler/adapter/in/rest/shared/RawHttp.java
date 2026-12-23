package io.github.akolpako.jobscrawler.adapter.in.rest.shared;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

/** Sends a request byte for byte as written, because HTTP clients write or correct the {@code Host} themselves. */
record RawHttp(int port) {

    private static final int TIMEOUT_MS = 20_000;

    /**
     * @param requestLine such as {@code GET / HTTP/1.1}
     * @param headers     whole header lines, such as {@code Host: localhost}
     */
    RawResponse send(String requestLine, String... headers) {
        return exchange(requestLine + "\r\n" + lines(headers) + "Connection: close\r\n\r\n");
    }

    RawResponse get(String path, String... headers) {
        return send("GET " + path + " HTTP/1.1", headers);
    }

    RawResponse postJson(String path, String body, String... headers) {
        return exchange("POST " + path + " HTTP/1.1\r\n" + lines(headers)
                + "Content-Type: application/json\r\nAccept: application/json, text/event-stream\r\nContent-Length: "
                + body.getBytes(StandardCharsets.UTF_8).length + "\r\nConnection: close\r\n\r\n" + body);
    }

    private static String lines(String... headers) {
        return headers.length == 0 ? "" : String.join("\r\n", headers) + "\r\n";
    }

    private RawResponse exchange(String request) {
        try (Socket socket = new Socket(InetAddress.getLoopbackAddress(), port)) {
            socket.setSoTimeout(TIMEOUT_MS);
            socket.getOutputStream().write(request.getBytes(StandardCharsets.UTF_8));
            return RawResponse.parse(new String(socket.getInputStream().readAllBytes(), StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    record RawResponse(int status, String head, String body) {

        private static RawResponse parse(String text) {
            String[] parts = text.split("\r\n\r\n", 2);
            return new RawResponse(Integer.parseInt(parts[0].split(" ")[1]), parts[0], parts[1]);
        }
    }
}
