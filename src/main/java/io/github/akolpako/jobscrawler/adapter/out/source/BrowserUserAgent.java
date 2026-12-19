package io.github.akolpako.jobscrawler.adapter.out.source;

/**
 * The desktop Chrome on a Mac every request of the server made for a browser names: the pages and logos of employers
 * and the fragments of LinkedIn. One version for all, so no two requests of the server name different browsers.
 *
 * <p>The version is that of the TLS profile the requests of LinkedIn carry
 * ({@code CurlImpersonateProperties.DEFAULT_TARGET}), so that headers and handshake name one browser. It is raised only
 * together with that profile, to the version of the newest profile the curl-impersonate library has, not to the newest
 * Chrome.
 */
public final class BrowserUserAgent {

    public static final String VERSION = "154";
    public static final String VALUE = "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 "
            + "(KHTML, like Gecko) Chrome/" + VERSION + ".0.0.0 Safari/537.36";
    /**
     * Chromium derives the GREASE brand, its version and the order of the brands from the major version
     * ({@code GenerateBrandVersionList} in {@code components/embedder_support/user_agent_utils.cc}): for 154 the
     * brand is {@code Not A(Brand}, version 99, last of three, after {@code Chromium} and {@code Google Chrome}.
     */
    public static final String SEC_CH_UA =
            "\"Chromium\";v=\"" + VERSION + "\", \"Google Chrome\";v=\"" + VERSION + "\", \"Not A(Brand\";v=\"99\"";

    public static final String ACCEPT_LANGUAGE = "en-US,en;q=0.9,de;q=0.8";

    private BrowserUserAgent() {}
}
