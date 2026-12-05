package io.github.akolpako.jobscrawler.adapter.out.source;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

/**
 * The square icon a home page declares in its {@code <link>} elements: the largest {@code apple-touch-icon} (or
 * {@code apple-touch-icon-precomposed}), otherwise the largest {@code icon} whose {@code sizes} reach
 * {@value #MIN_SIDE} pixels, otherwise the first {@code icon} without {@code sizes}. An SVG is never taken, nor an
 * icon of {@code sizes="any"}. An icon without {@code sizes} may be a favicon of 16 pixels: the check of the picture
 * itself refuses it then.
 */
final class HomePageIcons {

    static final int MIN_SIDE = 32;
    private static final Pattern SIZE = Pattern.compile("(\\d+)x(\\d+)");
    private static final Comparator<Candidate> LARGEST_FIRST =
            Comparator.comparingInt(Candidate::side).reversed();

    private HomePageIcons() {}

    /**
     * @param html    the page as read, perhaps cut at a size limit: the {@code <head>} comes first
     * @param address where the page came from after redirects; relative links resolve against it or the page's
     *                {@code <base>}
     * @return the absolute address of the icon; empty when the page declares none the server takes
     */
    static Optional<String> declared(byte[] html, String address) {
        Document page = parse(html, address);
        List<Candidate> candidates = page.select("link[rel][href]").stream()
                .map(HomePageIcons::candidate)
                .flatMap(Optional::stream)
                .toList();
        Optional<Candidate> touch = candidates.stream().filter(Candidate::touch).min(LARGEST_FIRST);
        if (touch.isPresent()) {
            return touch.map(Candidate::href);
        }
        Optional<Candidate> sized = candidates.stream()
                .filter(candidate -> candidate.side() >= MIN_SIDE)
                .min(LARGEST_FIRST);
        if (sized.isPresent()) {
            return sized.map(Candidate::href);
        }
        return candidates.stream().filter(Candidate::unsized).findFirst().map(Candidate::href);
    }

    private static Document parse(byte[] html, String address) {
        try {
            return Jsoup.parse(new ByteArrayInputStream(html), null, address);
        } catch (IOException e) {
            throw new UncheckedIOException("A page in memory could not be parsed", e);
        }
    }

    private static Optional<Candidate> candidate(Element link) {
        List<String> rel =
                Arrays.asList(link.attr("rel").toLowerCase(Locale.ROOT).split("\\s+"));
        boolean touch = rel.contains("apple-touch-icon") || rel.contains("apple-touch-icon-precomposed");
        if (!touch && !rel.contains("icon")) {
            return Optional.empty();
        }
        String href = link.absUrl("href");
        String lower = href.toLowerCase(Locale.ROOT);
        boolean web = lower.startsWith("https://") || lower.startsWith("http://");
        boolean svg = link.attr("type").toLowerCase(Locale.ROOT).contains("svg")
                || lower.replaceFirst("[?#].*$", "").endsWith(".svg");
        if (!web || svg) {
            return Optional.empty();
        }
        String sizes = link.attr("sizes");
        return Optional.of(new Candidate(href, touch, side(sizes), sizes.isBlank()));
    }

    /** The shorter side of the largest size in {@code sizes}; 0 when it names none, as {@code any} or nothing. */
    private static int side(String sizes) {
        Matcher size = SIZE.matcher(sizes.toLowerCase(Locale.ROOT));
        int largest = 0;
        while (size.find()) {
            largest = Math.max(largest, Math.min(parsed(size.group(1)), parsed(size.group(2))));
        }
        return largest;
    }

    private static int parsed(String digits) {
        return digits.length() > 5 ? Integer.MAX_VALUE : Integer.parseInt(digits);
    }

    /** @param unsized the link has no {@code sizes} at all */
    private record Candidate(String href, boolean touch, int side, boolean unsized) {}
}
