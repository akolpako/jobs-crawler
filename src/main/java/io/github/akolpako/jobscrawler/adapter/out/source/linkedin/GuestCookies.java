package io.github.akolpako.jobscrawler.adapter.out.source.linkedin;

import java.time.Instant;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * The cookies the site set for the guest during one collection run, sent back with the run's next requests as a
 * browser sends them: the value exactly as set, quotes included. All requests go to one host, so domain and path are
 * not matched; a cookie the site expires is dropped.
 */
final class GuestCookies {

    private final Map<String, String> values = new LinkedHashMap<>();

    /** The {@code Cookie} header for the next request; empty before the site has set one. */
    Optional<String> header() {
        if (values.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(values.entrySet().stream()
                .map(cookie -> cookie.getKey() + "=" + cookie.getValue())
                .collect(Collectors.joining("; ")));
    }

    /** Takes the {@code Set-Cookie} headers of an answer received at {@code now}; one without a name is skipped. */
    void take(List<String> setCookies, Instant now) {
        setCookies.forEach(setCookie -> take(setCookie, now));
    }

    /** The name a {@code Set-Cookie} header sets; empty when it has none. */
    static Optional<String> name(String setCookie) {
        String pair = setCookie.split(";", 2)[0];
        int equals = pair.indexOf('=');
        if (equals <= 0) {
            return Optional.empty();
        }
        String name = pair.substring(0, equals).strip();
        return name.isEmpty() ? Optional.empty() : Optional.of(name);
    }

    private void take(String setCookie, Instant now) {
        Optional<String> named = name(setCookie);
        if (named.isEmpty()) {
            return;
        }
        String name = named.get();
        String[] parts = setCookie.split(";");
        int equals = parts[0].indexOf('=');
        if (expired(parts, now)) {
            values.remove(name);
            return;
        }
        values.put(name, parts[0].substring(equals + 1).strip());
    }

    private static boolean expired(String[] parts, Instant now) {
        for (int i = 1; i < parts.length; i++) {
            String attribute = parts[i].strip();
            String lower = attribute.toLowerCase(Locale.ROOT);
            if (lower.startsWith("max-age=")) {
                String age = attribute.substring("max-age=".length()).strip();
                return age.equals("0") || age.startsWith("-");
            }
            if (lower.startsWith("expires=")
                    && before(attribute.substring("expires=".length()).strip(), now)) {
                return true;
            }
        }
        return false;
    }

    private static boolean before(String date, Instant now) {
        try {
            return ZonedDateTime.parse(date, DateTimeFormatter.RFC_1123_DATE_TIME)
                    .toInstant()
                    .isBefore(now);
        } catch (DateTimeParseException e) {
            return false;
        }
    }
}
