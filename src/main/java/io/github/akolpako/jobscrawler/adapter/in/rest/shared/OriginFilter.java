package io.github.akolpako.jobscrawler.adapter.in.rest.shared;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Keeps web pages of other sites away from the server: the server has no authentication and listens on localhost, so
 * any page open in the user's browser could otherwise call it.
 *
 * <p>A request without an {@code Origin} header passes: browsers send one with every cross-origin call and with every
 * {@code POST}, {@code PUT}, {@code PATCH} and {@code DELETE}, while curl and agents send none. A request with one
 * passes when the origin is listed in {@code jobs.web.allowed-origins}, or when it is the server's own origin, that is
 * equal to the {@code Host} header, on a loopback name ({@code localhost}, {@code 127.0.0.1}, {@code [::1]}). The
 * loopback condition stops DNS rebinding: a foreign name that resolves to 127.0.0.1 has a matching {@code Host} but is
 * not a loopback name. Covers every path, {@code /api} and {@code /mcp} included.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
@EnableConfigurationProperties(WebProperties.class)
class OriginFilter extends OncePerRequestFilter {

    private static final Set<String> LOOPBACK_HOSTS = Set.of("localhost", "127.0.0.1", "[::1]");
    private static final Set<String> WEB_SCHEMES = Set.of("http", "https");
    private static final String FORBIDDEN_BODY = """
            {"type":"about:blank","title":"Forbidden","status":403,\
            "detail":"Requests from pages of other origins are not allowed"}""";

    private final Set<String> allowedOrigins;

    OriginFilter(WebProperties properties) {
        this.allowedOrigins = Set.copyOf(properties.allowedOrigins());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String origin = request.getHeader(HttpHeaders.ORIGIN);
        if (origin == null || allowed(origin, request.getHeader(HttpHeaders.HOST))) {
            chain.doFilter(request, response);
            return;
        }
        response.setStatus(HttpStatus.FORBIDDEN.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.getWriter().write(FORBIDDEN_BODY);
    }

    private boolean allowed(String origin, @Nullable String host) {
        if (allowedOrigins.contains(origin)) {
            return true;
        }
        if (host == null) {
            return false;
        }
        URI uri;
        try {
            uri = new URI(origin);
        } catch (URISyntaxException e) {
            return false;
        }
        String scheme = uri.getScheme();
        String name = uri.getHost();
        String authority = uri.getRawAuthority();
        return scheme != null
                && name != null
                && authority != null
                && WEB_SCHEMES.contains(scheme.toLowerCase(Locale.ROOT))
                && LOOPBACK_HOSTS.contains(name.toLowerCase(Locale.ROOT))
                && authority.equalsIgnoreCase(host);
    }
}
