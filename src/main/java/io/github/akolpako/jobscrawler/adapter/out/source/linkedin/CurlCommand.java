package io.github.akolpako.jobscrawler.adapter.out.source.linkedin;

import java.net.InetSocketAddress;
import java.net.Proxy;
import java.net.ProxySelector;
import java.net.SocketAddress;
import java.net.URI;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import org.springframework.http.HttpHeaders;

/**
 * The arguments of one curl-impersonate process. Arguments go as an array without a shell; a header that could
 * break out of its argument is refused before anything starts. {@code Content-Length} is left out: a buffering
 * interceptor of Spring sets it to 0 on a GET, and a browser does not send it.
 *
 * <p>The profile orders the headers its own way even with its headers off, whatever the order of the {@code -H}
 * arguments, so the order of the request is named in {@code --http-header-order}. A header with several values goes
 * as one {@code -H} per value, which curl sends as separate fields; {@code --split-cookies} of the build splits only
 * cookies given with {@code -b}, so it is not used.
 */
final class CurlCommand {

    /** The weight Chrome gives the stream of a fetch; the profile has that of a page. */
    private static final String FETCH_WEIGHT = "220";

    private CurlCommand() {}

    /**
     * @throws IllegalArgumentException on a header value with CR or LF, or blank, which curl reads as removing the
     *     header; on a name starting with {@code @} or {@code -}, which curl would read as a file or an option, or
     *     holding {@code :}, {@code ;} or {@code ,}
     */
    static List<String> of(CurlImpersonateProperties curl, Timeouts timeouts, Request request) {
        request.headers().forEach(CurlCommand::checkHeader);
        List<String> args = new ArrayList<>();
        args.add(curl.path());
        args.add("-q");
        args.addAll(List.of("--impersonate", curl.target() + ":no", "--compressed", "-sS"));
        if ("http".equals(request.uri().getScheme())) {
            args.add("--http1.1");
        }
        args.addAll(List.of("--connect-timeout", seconds(timeouts.connect())));
        args.addAll(List.of("--max-time", seconds(timeouts.total())));
        args.addAll(proxy(request.uri()));
        String caBundle = curl.caBundle();
        if (caBundle != null) {
            args.addAll(List.of("--cacert", caBundle));
        }
        args.addAll(List.of("--http2-stream-weight", FETCH_WEIGHT));
        args.addAll(List.of("--http-header-order", order(request.headers())));
        args.addAll(List.of("-D", request.headerDump().toString()));
        request.headers().forEach((name, values) -> {
            if (!HttpHeaders.CONTENT_LENGTH.equalsIgnoreCase(name)) {
                values.forEach(value -> args.addAll(List.of("-H", name + ": " + value)));
            }
        });
        args.addAll(List.of("--url", request.uri().toString()));
        return args;
    }

    private static String order(HttpHeaders headers) {
        return headers.headerNames().stream()
                .filter(name -> !HttpHeaders.CONTENT_LENGTH.equalsIgnoreCase(name))
                .map(name -> name.toLowerCase(Locale.ROOT))
                .collect(Collectors.joining(","));
    }

    private static void checkHeader(String name, List<String> values) {
        if (name.isBlank()
                || name.startsWith("@")
                || name.startsWith("-")
                || name.indexOf(':') >= 0
                || name.indexOf(';') >= 0
                || name.indexOf(',') >= 0
                || hasLineBreak(name)) {
            throw new IllegalArgumentException("Header name not allowed: " + name);
        }
        if (values.stream().anyMatch(CurlCommand::hasLineBreak)) {
            throw new IllegalArgumentException("Header " + name + " has a line break in its value");
        }
        if (values.stream().anyMatch(String::isBlank)) {
            throw new IllegalArgumentException("Header " + name + " has a blank value");
        }
    }

    private static boolean hasLineBreak(String text) {
        return text.indexOf('\r') >= 0 || text.indexOf('\n') >= 0;
    }

    private static List<String> proxy(URI uri) {
        ProxySelector selector = ProxySelector.getDefault();
        List<Proxy> proxies = selector == null ? List.of() : selector.select(uri);
        Proxy proxy = proxies.isEmpty() ? Proxy.NO_PROXY : proxies.getFirst();
        return switch (proxy.type()) {
            case DIRECT -> List.of("--noproxy", "*");
            case HTTP -> List.of("--proxy", "http://" + hostAndPort(proxy.address()));
            case SOCKS -> List.of("--proxy", "socks5h://" + hostAndPort(proxy.address()));
        };
    }

    private static String hostAndPort(SocketAddress address) {
        if (!(address instanceof InetSocketAddress inet)) {
            throw new IllegalStateException("Proxy without a host and port: " + address);
        }
        String host = inet.getHostString();
        return (host.contains(":") ? "[" + host + "]" : host) + ":" + inet.getPort();
    }

    private static String seconds(Duration duration) {
        return String.format(Locale.ROOT, "%.3f", duration.toMillis() / 1000.0);
    }

    /** The limits of one process: connecting, and the whole exchange. */
    record Timeouts(Duration connect, Duration total) {}

    /** What one process sends, and the file it writes the response head to. */
    record Request(URI uri, HttpHeaders headers, Path headerDump) {}
}
