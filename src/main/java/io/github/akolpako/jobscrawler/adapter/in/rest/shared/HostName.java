package io.github.akolpako.jobscrawler.adapter.in.rest.shared;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The name in a {@code Host} header: lower case, without the port. */
final class HostName {

    /** A name, an IPv4 address or an IPv6 address in brackets, in lower case. */
    static final String PATTERN = "[a-z0-9._-]+|\\[[0-9a-f:.]+]";

    private static final Pattern HOST = Pattern.compile("(?<name>" + PATTERN + ")(?::\\d{1,5})?");

    private HostName() {}

    /**
     * @param headers every {@code Host} header of a request
     * @return empty unless there is exactly one and it holds a name with an optional port and nothing else
     */
    static Optional<String> of(List<String> headers) {
        if (headers.size() != 1) {
            return Optional.empty();
        }
        Matcher host = HOST.matcher(headers.getFirst().toLowerCase(Locale.ROOT));
        return host.matches() ? Optional.of(host.group("name")) : Optional.empty();
    }
}
