package io.github.akolpako.jobscrawler.application.company;

import io.github.akolpako.jobscrawler.application.port.out.company.HomePage;
import io.github.akolpako.jobscrawler.application.port.out.company.HomePageReader;
import io.github.akolpako.jobscrawler.application.port.out.company.LogoRefusedException;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * The icons of a company's site worth downloading, best first: the one its home page declares, then the
 * {@code apple-touch-icon.png} and the {@code favicon.ico} browsers look for at the root of the site the page came
 * from after redirects. Reading
 * the page is one request; what it gives no icon for is added to the failures. A declared icon carries the page in
 * its label, so a refusal of the server that read the page always names the page.
 */
final class SiteIcons {

    static final String ROOT_ICON = "/apple-touch-icon.png";
    static final String FAVICON = "/favicon.ico";
    /** The start of the failure of a page that declares no icon the server takes. */
    static final String NO_ICON_DECLARED = "the page declares no apple-touch-icon and no icon the server takes";

    private final HomePageReader pages;

    SiteIcons(HomePageReader pages) {
        this.pages = pages;
    }

    /**
     * @param website the company's site, with or without {@code https://}
     * @return the links to download in order; empty, without a request, when {@code website} names no host
     */
    List<SiteIcon> links(String website, LogoFailures failures) {
        String address = website.contains("://") ? website : "https://" + website;
        String root = siteRoot(address);
        if (root == null) {
            failures.add("website '" + website + "' is not a web address", false);
            return List.of();
        }
        List<SiteIcon> links = new ArrayList<>();
        try {
            HomePage page = pages.read(address);
            String icon = page.icon();
            if (icon == null) {
                failures.add(address + ": " + NO_ICON_DECLARED, false);
            } else {
                links.add(new SiteIcon(icon, icon + " (declared by " + address + ")"));
            }
            String answered = siteRoot(page.address());
            root = answered == null ? root : answered;
        } catch (LogoRefusedException e) {
            failures.add(address, e);
        }
        for (String fallback : List.of(root + ROOT_ICON, root + FAVICON)) {
            if (links.stream().noneMatch(link -> link.link().equals(fallback))) {
                links.add(new SiteIcon(fallback, fallback));
            }
        }
        return links;
    }

    /** @param label what a failure of the link is reported under */
    record SiteIcon(String link, String label) {}

    /** {@code https://example.com} of {@code https://example.com/about}; {@code null} when it names no host. */
    private static @Nullable String siteRoot(String address) {
        try {
            URI uri = new URI(address.strip());
            String scheme = uri.getScheme();
            String host = uri.getHost();
            if (host == null || scheme == null) {
                return null;
            }
            return scheme + "://" + host + (uri.getPort() < 0 ? "" : ":" + uri.getPort());
        } catch (URISyntaxException e) {
            return null;
        }
    }
}
