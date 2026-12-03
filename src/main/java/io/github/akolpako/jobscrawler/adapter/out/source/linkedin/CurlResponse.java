package io.github.akolpako.jobscrawler.adapter.out.source.linkedin;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.client.ClientHttpResponse;

/** The answer of one curl-impersonate process: its head from the {@code -D} file and the body it printed. */
final class CurlResponse implements ClientHttpResponse {

    private final HttpStatusCode status;
    private final String statusText;
    private final HttpHeaders headers;
    private final byte[] body;

    private CurlResponse(HttpStatusCode status, String statusText, HttpHeaders headers, byte[] body) {
        this.status = status;
        this.statusText = statusText;
        this.headers = headers;
        this.body = body;
    }

    /**
     * Reads the last block of the head: a proxy's answer to CONNECT and 1xx answers come before it in the same file.
     * {@code Content-Encoding} and {@code Content-Length} are dropped, as a browser drops them for its page: curl
     * has already unpacked the body, so they describe bytes nobody reads, and a client trusting them would unpack
     * twice or cut the body.
     *
     * @throws IllegalStateException when the head has no status line
     */
    static CurlResponse parse(String head, byte[] body) {
        List<String> block = lastBlock(head);
        if (block.isEmpty()) {
            throw new IllegalStateException("curl-impersonate wrote no response head");
        }
        String[] statusLine = block.getFirst().split(" ", 3);
        if (statusLine.length < 2 || !statusLine[0].startsWith("HTTP/")) {
            throw new IllegalStateException("Not a status line: " + block.getFirst());
        }
        HttpStatusCode status = HttpStatusCode.valueOf(Integer.parseInt(statusLine[1].trim()));
        HttpHeaders headers = new HttpHeaders();
        block.stream().skip(1).forEach(line -> addHeader(headers, line));
        headers.remove(HttpHeaders.CONTENT_ENCODING);
        headers.remove(HttpHeaders.CONTENT_LENGTH);
        return new CurlResponse(status, statusLine.length > 2 ? statusLine[2].trim() : "", headers, body);
    }

    private static List<String> lastBlock(String head) {
        List<String> last = List.of();
        List<String> current = new ArrayList<>();
        for (String line : head.split("\r?\n", -1)) {
            if (!line.isEmpty()) {
                current.add(line);
                continue;
            }
            if (!current.isEmpty()) {
                last = current;
                current = new ArrayList<>();
            }
        }
        return current.isEmpty() ? last : current;
    }

    private static void addHeader(HttpHeaders headers, String line) {
        int colon = line.indexOf(':');
        if (colon <= 0) {
            throw new IllegalStateException("Not a header line: " + line);
        }
        headers.add(line.substring(0, colon).trim(), line.substring(colon + 1).trim());
    }

    @Override
    public HttpStatusCode getStatusCode() {
        return status;
    }

    @Override
    public String getStatusText() {
        return statusText;
    }

    @Override
    public HttpHeaders getHeaders() {
        return headers;
    }

    @Override
    public InputStream getBody() {
        return new ByteArrayInputStream(body);
    }

    @Override
    public void close() {
        // the body is already in memory and the process has ended
    }
}
