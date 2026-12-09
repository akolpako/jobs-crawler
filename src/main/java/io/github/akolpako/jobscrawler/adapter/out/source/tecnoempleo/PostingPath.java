package io.github.akolpako.jobscrawler.adapter.out.source.tecnoempleo;

import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;
import org.springframework.web.util.UriUtils;

/**
 * The path of a posting on the site, {@code <title>/<technologies>/rf-<20 hex digits>}, which is the posting's
 * external id. Its shape is checked rather than its alphabet: titles may hold {@code .} or {@code +}, while no
 * segment may climb out of the path, split into another one or carry a query.
 */
final class PostingPath {

    static final String HOST = "www.tecnoempleo.com";

    private static final Pattern NUMBER = Pattern.compile("rf-[0-9a-f]{20}");
    private static final int MAX_SEGMENTS = 4;

    private PostingPath() {}

    /**
     * The external id of a card's link: the decoded segments of its path.
     *
     * @return empty when the link is not a posting address of the site
     */
    static Optional<String> ofLink(String link) {
        URI uri;
        try {
            uri = new URI(link.strip());
        } catch (URISyntaxException e) {
            return Optional.empty();
        }
        String rawPath = uri.getRawPath();
        if (!"https".equals(uri.getScheme())
                || !HOST.equals(uri.getRawAuthority())
                || uri.getRawQuery() != null
                || uri.getRawFragment() != null
                || rawPath == null
                || !rawPath.startsWith("/")) {
            return Optional.empty();
        }
        List<String> segments;
        try {
            segments = Arrays.stream(rawPath.substring(1).split("/", -1))
                    .map(segment -> UriUtils.decode(segment, StandardCharsets.UTF_8))
                    .toList();
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
        return valid(segments) ? Optional.of(String.join("/", segments)) : Optional.empty();
    }

    /**
     * The segments of a stored external id, to be encoded one by one into the address of a request.
     *
     * @return empty when the id is not a posting path of the site
     */
    static Optional<List<String>> segments(String externalId) {
        List<String> segments = List.of(externalId.split("/", -1));
        return valid(segments) && segments.stream().allMatch(PostingPath::staysOneSegmentDecoded)
                ? Optional.of(segments)
                : Optional.empty();
    }

    /** The {@code rf-} number that ends the path. */
    static String number(List<String> segments) {
        return segments.getLast();
    }

    private static boolean valid(List<String> segments) {
        return !segments.isEmpty()
                && segments.size() <= MAX_SEGMENTS
                && segments.stream().allMatch(PostingPath::isSegment)
                && NUMBER.matcher(segments.getLast()).matches();
    }

    private static boolean isSegment(String segment) {
        return !segment.isEmpty()
                && !".".equals(segment)
                && !"..".equals(segment)
                && segment.codePoints().noneMatch(PostingPath::isForbidden);
    }

    /** {@code %2F} in a stored id would turn into a slash wherever the id is decoded again. */
    private static boolean staysOneSegmentDecoded(String segment) {
        try {
            return isSegment(UriUtils.decode(segment, StandardCharsets.UTF_8));
        } catch (IllegalArgumentException e) {
            return true;
        }
    }

    private static boolean isForbidden(int c) {
        return c == '/' || c == '\\' || c == '?' || c == '#' || Character.isISOControl(c);
    }
}
