package io.github.akolpako.jobscrawler.adapter.in.rest.shared;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.Collections;
import java.util.Locale;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Keeps web pages of other sites away from the server: the server has no authentication and listens on localhost, so
 * any page open in the user's browser could otherwise call it. Covers every path: the pages, {@code /api} and
 * {@code /mcp}.
 *
 * <p>First the {@code Host} header: its name is a loopback name ({@code localhost}, {@code 127.0.0.1}, {@code [::1]})
 * or that of an origin in {@code jobs.web.allowed-origins}. This stops DNS rebinding, a foreign name that is made to
 * resolve to 127.0.0.1: for the browser the server is then that page's own site, and it sends no {@code Origin} with a
 * {@code GET}. The port is not compared, because it says nothing about whose name it is and differs behind a container
 * or a proxy. {@code X-Forwarded-Host} and {@code Forwarded} are not read: a page can set them.
 *
 * <p>Then the {@code Origin} header, when there is one: browsers send it with every cross-origin call that can read or
 * change data, while curl and agents send none. The origin is listed in {@code jobs.web.allowed-origins}, or it is the
 * server's own on a loopback name, that is equal to {@code Host}.
 */
@Component
@Order(BrowserHeadersFilter.ORDER + 1)
@EnableConfigurationProperties(WebProperties.class)
class OriginFilter extends OncePerRequestFilter {

    private static final Set<String> LOOPBACK_HOSTS = Set.of("localhost", "127.0.0.1", "[::1]");
    private static final Set<String> WEB_SCHEMES = Set.of("http", "https");
    private static final String FOREIGN_HOST = """
            {"type":"about:blank","title":"Forbidden","status":403,\
            "detail":"The program does not answer under this address. Open it as localhost, for example \
            http://localhost:8731, or list the address in the setting JOBS_WEB_ALLOWED_ORIGINS, for example \
            JOBS_WEB_ALLOWED_ORIGINS=http://jobs.home.lan:8731, and start the program again. With Docker the \
            setting is a line in the file .env next to docker-compose.yml, and docker compose up -d applies it."}""";
    private static final String FOREIGN_ORIGIN = """
            {"type":"about:blank","title":"Forbidden","status":403,\
            "detail":"Requests from pages of other origins are not allowed"}""";

    private final Set<String> allowedOrigins;
    private final Set<String> allowedHosts;

    OriginFilter(WebProperties properties) {
        this.allowedOrigins = Set.copyOf(properties.allowedOrigins());
        this.allowedHosts = properties.allowedHosts();
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (!ownHost(request)) {
            refuse(response, FOREIGN_HOST);
            return;
        }
        String origin = request.getHeader(HttpHeaders.ORIGIN);
        if (origin != null && !allowed(origin, request.getHeader(HttpHeaders.HOST))) {
            refuse(response, FOREIGN_ORIGIN);
            return;
        }
        chain.doFilter(request, response);
    }

    private static void refuse(HttpServletResponse response, String body) throws IOException {
        response.setStatus(HttpStatus.FORBIDDEN.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.getWriter().write(body);
    }

    private boolean ownHost(HttpServletRequest request) {
        return HostName.of(Collections.list(request.getHeaders(HttpHeaders.HOST)))
                .filter(name -> LOOPBACK_HOSTS.contains(name) || allowedHosts.contains(name))
                .isPresent();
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
