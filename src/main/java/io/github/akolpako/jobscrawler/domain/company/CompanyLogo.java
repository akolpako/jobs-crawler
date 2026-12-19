package io.github.akolpako.jobscrawler.domain.company;

import io.github.akolpako.jobscrawler.domain.shared.Texts;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.IntStream;
import org.jspecify.annotations.Nullable;

/**
 * Whether the server holds a logo of the company. The picture itself is kept apart from the company; this says what
 * was tried, so that a link is downloaded once and tried again only when another link comes.
 */
public sealed interface CompanyLogo {

    /** Nothing tried yet: the letters of the name stand for the company. */
    CompanyLogo NONE = new None();

    /** Whether the server holds the picture. */
    default boolean stored() {
        return this instanceof Stored;
    }

    /**
     * Whether downloading {@code link} may give a logo the company lacks: not the link that was refused last, unless
     * it failed for a while only (no answer, a fault of the server) fewer than {@link Refused#MAX_ATTEMPTS} times.
     */
    default boolean worthTrying(String link) {
        return switch (this) {
            case None none -> true;
            case NotFound notFound -> true;
            case Stored stored -> false;
            case Refused refused -> !refused.link().equals(link) || refused.retryable();
        };
    }

    /**
     * Whether the logo agent should look for this company's logo: it has none, the agent did not find it before, no
     * link was refused for good, and no posting showed a link the server will try itself after a collection, once a
     * text of the company is taken.
     *
     * @param postingLink the logo a site showed with a posting of the company; {@code null} when none did
     */
    default boolean toFind(@Nullable String postingLink) {
        if (stored() || this instanceof NotFound || this instanceof Refused refused && !refused.retryable()) {
            return false;
        }
        return postingLink == null || !worthTrying(postingLink);
    }

    record None() implements CompanyLogo {}

    /**
     * The logo agent found neither the company's site nor a logo of it; it is not asked again. A link a posting shows
     * later is still tried.
     */
    record NotFound(Instant at) implements CompanyLogo {

        public NotFound {
            Objects.requireNonNull(at, "at");
        }
    }

    /** @param from the link the picture was downloaded from */
    record Stored(String from, Instant at) implements CompanyLogo {

        public Stored {
            Texts.requireNonBlank(from, "from");
            Objects.requireNonNull(at, "at");
        }
    }

    /**
     * @param link      the link given for the logo, which is not downloaded again unless the failure was temporary
     * @param reason    why neither it nor what was tried after it gave a logo
     * @param temporary every link tried failed for a while only: no answer in time, a fault of the server
     * @param attempts  how many times this link was tried; {@code 1} after the first refusal
     */
    record Refused(String link, String reason, Instant at, boolean temporary, int attempts) implements CompanyLogo {

        /** A link that fails for a while only is tried this many times, once a collection. */
        public static final int MAX_ATTEMPTS = 3;
        /**
         * The whole reason when only the {@code apple-touch-icon.png} at the root of a site was tried and the site
         * had nothing there: an answer of 4xx, or a page instead of a picture.
         */
        private static final Pattern ROOT_ICON_ONLY = Pattern.compile(
                "(https?://[^/\\s;]+)/apple-touch-icon\\.png: (?:\\S+ answered HTTP 4\\d\\d|the file is not an image)");

        private static final Pattern SITE_ROOT = Pattern.compile("^(https?://[^/?#]+)");
        private static final String ROOT_ICON = "/apple-touch-icon.png";
        /** What follows an icon a page declares in a reason: such an icon is a picture, not a page. */
        private static final String DECLARED = " (declared by ";

        private static final Pattern SITE_HOST = Pattern.compile("^https?://([^/?#:\\s]+)");
        private static final Pattern ROOT_ICON_LINK =
                Pattern.compile("https?://([^/?#:\\s]+)(?::\\d+)?/apple-touch-icon\\.png");
        private static final Pattern SITE_REFUSAL = Pattern.compile("(\\S+) answered HTTP 40[013]");
        private static final String NO_ICON_DECLARED = ": the page declares no apple-touch-icon";
        private static final String FAVICON = "/favicon.ico";

        public Refused {
            Texts.requireNonBlank(link, "link");
            Texts.requireNonBlank(reason, "reason");
            Objects.requireNonNull(at, "at");
            if (attempts < 1) {
                throw new IllegalArgumentException("attempts must be at least 1");
            }
        }

        /** A final refusal: a page instead of a picture, an unsuitable picture, an answer of 4xx. */
        public Refused(String link, String reason, Instant at) {
            this(link, reason, at, false, 1);
        }

        /**
         * Whether this refusal came of a site alone whose root had no {@code apple-touch-icon.png}, before the server
         * read home pages for the icon they declare: such a company is worth another search. A refusal of the server
         * that read the page names the page in its reason, and one of that icon given as the link itself is a refusal
         * of a picture: neither is one.
         */
        public boolean missedAtTheSiteRoot() {
            Matcher tried = ROOT_ICON_ONLY.matcher(reason);
            Matcher root = SITE_ROOT.matcher(link.strip().toLowerCase(Locale.ROOT));
            if (temporary || !tried.matches() || !root.find()) {
                return false;
            }
            String site = tried.group(1).toLowerCase(Locale.ROOT);
            return root.group(1).equals(site)
                    && !link.strip().toLowerCase(Locale.ROOT).equals(site + ROOT_ICON);
        }

        /**
         * Whether the company's own site turned the server away before any picture: its home page or the
         * {@code apple-touch-icon.png} at its root answered 400, 401 or 403, itself or after a redirect within the
         * site. Such a site may let a request through that looks more like a browser, so the company is worth another
         * search. A refusal of a picture, of an icon the page declares or of a link on another service is none: the
         * page counts only when the root icon of the same site follows it in the reason, as it always does after a
         * page that could not be read.
         */
        public boolean turnedAwayBySite() {
            if (temporary) {
                return false;
            }
            List<String[]> steps = Arrays.stream(reason.split("; "))
                    .map(step -> step.split(": ", 2))
                    .filter(step -> step.length == 2)
                    .toList();
            String given = link.strip().toLowerCase(Locale.ROOT);
            return IntStream.range(0, steps.size()).anyMatch(i -> siteTurnedAway(steps, i, given));
        }

        /** Whether step {@code i} is a refusal of the site's root icon or of a page followed by that icon. */
        private static boolean siteTurnedAway(List<String[]> steps, int i, String given) {
            String[] step = steps.get(i);
            String rootIconHost = rootIconHost(step[0]);
            if (rootIconHost != null) {
                return !step[0].toLowerCase(Locale.ROOT).equals(given) && siteRefused(rootIconHost, step[1]);
            }
            if (i + 1 == steps.size() || step[0].contains(DECLARED)) {
                return false;
            }
            String nextRoot = rootIconHost(steps.get(i + 1)[0]);
            String pageHost = host(step[0]);
            return nextRoot != null && pageHost != null && nextRoot.equals(pageHost) && siteRefused(pageHost, step[1]);
        }

        private static boolean siteRefused(String siteHost, String message) {
            Matcher answered = SITE_REFUSAL.matcher(message);
            return answered.matches() && sameSite(siteHost, host(answered.group(1)));
        }

        private static boolean sameSite(String host, @Nullable String other) {
            return other != null && withoutWww(host).equals(withoutWww(other));
        }

        private static String withoutWww(String host) {
            return host.startsWith("www.") ? host.substring(4) : host;
        }

        /** @return the host of an {@code apple-touch-icon.png} at a site's root; {@code null} for any other link */
        private static @Nullable String rootIconHost(String label) {
            Matcher icon = ROOT_ICON_LINK.matcher(label.toLowerCase(Locale.ROOT));
            return icon.matches() ? icon.group(1) : null;
        }

        /** @return {@code null} when {@code address} is no web address with a host */
        private static @Nullable String host(String address) {
            Matcher site = SITE_HOST.matcher(address.strip().toLowerCase(Locale.ROOT));
            return site.find() ? site.group(1) : null;
        }

        /**
         * Whether the home page was read and declared no icon the server took, before the server tried the
         * {@code favicon.ico} at the site's root: an icon without {@code sizes} or that file may give a logo now. A
         * reason that names the {@code favicon.ico} came of a try that included it, so a company is given once.
         */
        public boolean missedTheFavicon() {
            return !temporary && reason.contains(NO_ICON_DECLARED) && !reason.contains(FAVICON);
        }

        /**
         * Whether the logo agent should be given the company again: {@link #missedAtTheSiteRoot()},
         * {@link #turnedAwayBySite()} or {@link #missedTheFavicon()}.
         */
        public boolean worthAnotherSearch() {
            return missedAtTheSiteRoot() || turnedAwayBySite() || missedTheFavicon();
        }

        /** Whether the same link is worth another attempt. */
        public boolean retryable() {
            return temporary && attempts < MAX_ATTEMPTS;
        }

        /**
         * The refusal after one more attempt at {@code link}: counted on from this one when it is the same link,
         * from one otherwise.
         */
        public static Refused after(CompanyLogo before, String link, String reason, boolean temporary, Instant at) {
            int attempts =
                    before instanceof Refused refused && refused.link().equals(link) ? refused.attempts() + 1 : 1;
            return new Refused(link, reason, at, temporary, attempts);
        }
    }
}
