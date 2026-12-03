package io.github.akolpako.jobscrawler.domain.tracker;

import java.net.URI;
import java.net.URISyntaxException;
import java.text.Normalizer;
import java.time.LocalDate;
import java.util.Locale;

/**
 * The forms in which two registrations of one application are compared: the link, or the company, the role and the
 * day together. They do not use the company suffixes of the settings, so a key does not go stale when those change.
 */
final class SameApplication {

    private SameApplication() {}

    /** The key of an application registered with this link. */
    static String linkKey(String link) {
        return "link:" + link(link);
    }

    /** The key of an application to this company as this role, sent on this day. */
    static String sameKey(String company, String role, LocalDate appliedAt) {
        return "same:" + text(company) + "|" + text(role) + "|" + appliedAt;
    }

    /**
     * The link without surrounding spaces and fragment, its scheme and host in lower case and one {@code /} at the
     * end of the path dropped. The query stays: employers' pages carry the posting's id in it. A link without a host,
     * or one {@link URI} cannot parse, stays as it is apart from the spaces and the fragment.
     */
    static String link(String link) {
        String stripped = link.strip();
        int hash = stripped.indexOf('#');
        String bare = hash < 0 ? stripped : stripped.substring(0, hash);
        URI uri;
        try {
            uri = new URI(bare);
        } catch (URISyntaxException e) {
            return bare;
        }
        String scheme = uri.getScheme();
        String authority = uri.getRawAuthority();
        String host = uri.getHost();
        if (scheme == null || authority == null || host == null) {
            return bare;
        }
        String path = uri.getRawPath();
        String trimmedPath = path != null && path.endsWith("/") ? path.substring(0, path.length() - 1) : path;
        String query = uri.getRawQuery();
        return scheme.toLowerCase(Locale.ROOT) + "://" + authority.replace(host, host.toLowerCase(Locale.ROOT))
                + (trimmedPath == null ? "" : trimmedPath) + (query == null ? "" : "?" + query);
    }

    /**
     * The text without diacritics, in lower case, with every run of other characters than letters and digits made one
     * space and no spaces at the ends: {@code "Glärnisch Insurance, AG"} becomes {@code "glarnisch insurance ag"}.
     */
    static String text(String text) {
        String decomposed = Normalizer.normalize(text, Normalizer.Form.NFKD).replaceAll("\\p{M}+", "");
        return decomposed
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^\\p{L}\\p{N}]+", " ")
                .strip();
    }
}
