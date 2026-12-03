package io.github.akolpako.jobscrawler.adapter.out.source.linkedin;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.client.AbstractClientHttpRequest;
import org.springframework.http.client.ClientHttpResponse;

/** One GET sent by one curl-impersonate process. */
final class CurlImpersonateRequest extends AbstractClientHttpRequest {

    private static final Logger log = LoggerFactory.getLogger(CurlImpersonateRequest.class);
    private static final int MAX_ERROR = 2048;
    private static final long GRACE_SECONDS = 5;

    private final URI uri;
    private final CurlImpersonateProperties curl;
    private final CurlCommand.Timeouts timeouts;
    private final ByteArrayOutputStream body = new ByteArrayOutputStream();

    CurlImpersonateRequest(URI uri, CurlImpersonateProperties curl, CurlCommand.Timeouts timeouts) {
        this.uri = uri;
        this.curl = curl;
        this.timeouts = timeouts;
    }

    @Override
    public HttpMethod getMethod() {
        return HttpMethod.GET;
    }

    @Override
    public URI getURI() {
        return uri;
    }

    @Override
    protected OutputStream getBodyInternal(HttpHeaders headers) {
        return body;
    }

    @Override
    protected ClientHttpResponse executeInternal(HttpHeaders headers) throws IOException {
        if (body.size() > 0) {
            throw new IllegalArgumentException("curl-impersonate sends GET without a body");
        }
        Path dir = Files.createTempDirectory("curl-impersonate");
        try {
            CurlCommand.Request request = new CurlCommand.Request(uri, headers, dir.resolve("headers"));
            List<String> command = CurlCommand.of(curl, timeouts, request);
            return run(command, request, dir);
        } finally {
            deleteQuietly(dir);
        }
    }

    private ClientHttpResponse run(List<String> command, CurlCommand.Request request, Path dir) throws IOException {
        Path out = dir.resolve("body");
        Path err = dir.resolve("stderr");
        Process process = start(command, out, err);
        try {
            if (!process.waitFor(timeouts.total().toSeconds() + GRACE_SECONDS, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                throw new IOException("curl-impersonate did not end in time: " + uri);
            }
        } catch (InterruptedException e) {
            process.destroyForcibly();
            Thread.currentThread().interrupt();
            throw new IOException("interrupted", e);
        }
        int exit = process.exitValue();
        if (exit != 0) {
            throw new IOException("curl-impersonate exited with " + exit + ": "
                    + firstBytes(err, MAX_ERROR).trim());
        }
        String head = Files.exists(request.headerDump())
                ? Files.readString(request.headerDump(), StandardCharsets.ISO_8859_1)
                : "";
        return CurlResponse.parse(head, readFirst(out, LinkedInSession.MAX_BODY));
    }

    private Process start(List<String> command, Path out, Path err) throws IOException {
        ProcessBuilder builder = new ProcessBuilder(command)
                .redirectInput(ProcessBuilder.Redirect.from(Path.of("/dev/null").toFile()))
                .redirectOutput(out.toFile())
                .redirectError(err.toFile());
        builder.environment().clear();
        try {
            return builder.start();
        } catch (IOException e) {
            throw new IOException("Cannot run curl-impersonate at " + curl.path() + ": " + e.getMessage(), e);
        }
    }

    private static String firstBytes(Path file, int limit) throws IOException {
        return new String(readFirst(file, limit), StandardCharsets.UTF_8);
    }

    private static byte[] readFirst(Path file, int limit) throws IOException {
        try (InputStream in = Files.newInputStream(file)) {
            return in.readNBytes(limit);
        }
    }

    /** A folder left behind must not hide the answer or the error of curl. */
    private static void deleteQuietly(Path dir) {
        try {
            deleteRecursively(dir);
        } catch (IOException | UncheckedIOException e) {
            log.warn("Cannot delete the temporary folder {}: {}", dir, e.toString());
        }
    }

    private static void deleteRecursively(Path dir) throws IOException {
        try (Stream<Path> paths = Files.walk(dir)) {
            for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(path);
            }
        }
    }
}
