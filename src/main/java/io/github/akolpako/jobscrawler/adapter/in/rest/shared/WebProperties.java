package io.github.akolpako.jobscrawler.adapter.in.rest.shared;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Bound from {@code jobs.web}.
 *
 * @param allowedOrigins the addresses under which the server is opened besides its loopback ones, such as
 *                       {@code http://jobs.home.lan:8731}; empty by default. Kept the way a browser writes an
 *                       {@code Origin}: lower case, without the default port and without a slash at the end. An entry
 *                       that is no such address stops the start, because it would silently allow nothing
 */
@ConfigurationProperties("jobs.web")
record WebProperties(@DefaultValue List<String> allowedOrigins) {

    private static final Pattern ADDRESS = Pattern.compile(
            "(?<scheme>[a-z][a-z0-9+.-]*)://(?<host>" + HostName.PATTERN + ")(?::(?<port>\\d{1,5}))?/?");
    private static final Map<String, String> DEFAULT_PORTS = Map.of("http", "80", "https", "443");

    WebProperties {
        allowedOrigins = allowedOrigins.stream()
                .filter(entry -> !entry.isBlank())
                .map(WebProperties::asBrowsersWriteIt)
                .toList();
    }

    /** The host names of the allowed origins, without ports. */
    Set<String> allowedHosts() {
        return allowedOrigins.stream()
                .map(origin -> address(origin).group("host"))
                .collect(Collectors.toUnmodifiableSet());
    }

    private static String asBrowsersWriteIt(String entry) {
        Matcher address = address(entry);
        String scheme = address.group("scheme");
        @Nullable String port = address.group("port");
        String origin = scheme + "://" + address.group("host");
        return port == null || port.equals(DEFAULT_PORTS.get(scheme)) ? origin : origin + ":" + port;
    }

    private static Matcher address(String entry) {
        Matcher address = ADDRESS.matcher(entry.strip().toLowerCase(Locale.ROOT));
        if (!address.matches()) {
            throw new IllegalArgumentException("jobs.web.allowed-origins (JOBS_WEB_ALLOWED_ORIGINS) holds \"" + entry
                    + "\", not an address such as http://jobs.home.lan:8731");
        }
        return address;
    }
}
