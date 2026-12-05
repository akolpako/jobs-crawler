package io.github.akolpako.jobscrawler.adapter.out.source;

import java.net.HttpCookie;
import java.net.URI;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * The cookies the answers of one call set, sent on with its redirects: a site that sets a cookie and redirects to a
 * check of it answers 400 to a client that comes back without. Kept for one call only. The minimum of the rules: a
 * cookie goes to its host, or to the hosts under its {@code Domain} when that names a domain with a dot, to paths
 * under its {@code Path} ({@code /} when not given), a {@code Secure} one over HTTPS only; one that expires is
 * dropped.
 */
final class RedirectCookies {

    private final Map<String, Cookie> cookies = new LinkedHashMap<>();

    void store(URI from, List<String> setCookies) {
        String host = host(from);
        for (String header : setCookies) {
            parse(header).ifPresent(cookie -> keep(host, cookie));
        }
    }

    /** @return the {@code Cookie} value for {@code target}; empty when no cookie goes there */
    Optional<String> header(URI target) {
        String host = host(target);
        String path = target.getRawPath() == null || target.getRawPath().isEmpty() ? "/" : target.getRawPath();
        boolean secure = "https".equalsIgnoreCase(target.getScheme());
        String value = cookies.values().stream()
                .filter(cookie -> cookie.goesTo(host, path, secure))
                .map(cookie -> cookie.name() + "=" + cookie.value())
                .collect(Collectors.joining("; "));
        return value.isEmpty() ? Optional.empty() : Optional.of(value);
    }

    private void keep(String host, HttpCookie parsed) {
        String domain = parsed.getDomain();
        String scope = domain == null ? host : stripDot(domain.toLowerCase(Locale.ROOT));
        boolean hostOnly = domain == null;
        if (!hostOnly && (!scope.contains(".") || !(host.equals(scope) || host.endsWith("." + scope)))) {
            return;
        }
        String path = parsed.getPath() == null || !parsed.getPath().startsWith("/") ? "/" : parsed.getPath();
        String key = parsed.getName() + "\n" + scope + "\n" + path;
        if (parsed.getMaxAge() == 0) {
            cookies.remove(key);
            return;
        }
        cookies.put(key, new Cookie(parsed.getName(), parsed.getValue(), scope, hostOnly, path, parsed.getSecure()));
    }

    private static Optional<HttpCookie> parse(String header) {
        try {
            return HttpCookie.parse("Set-Cookie: " + header).stream().findFirst();
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    private static String host(URI uri) {
        String host = uri.getHost();
        return host == null ? "" : host.toLowerCase(Locale.ROOT);
    }

    private static String stripDot(String domain) {
        return domain.startsWith(".") ? domain.substring(1) : domain;
    }

    private record Cookie(String name, String value, String scope, boolean hostOnly, String path, boolean secure) {

        boolean goesTo(String host, String requestPath, boolean overHttps) {
            boolean hostMatches = hostOnly ? host.equals(scope) : host.equals(scope) || host.endsWith("." + scope);
            boolean pathMatches =
                    requestPath.equals(path) || requestPath.startsWith(path.endsWith("/") ? path : path + "/");
            return hostMatches && pathMatches && (overHttps || !secure);
        }
    }
}
