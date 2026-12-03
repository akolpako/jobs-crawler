package io.github.akolpako.jobscrawler.adapter.out.source;

import io.github.akolpako.jobscrawler.application.port.out.company.HomePage;
import io.github.akolpako.jobscrawler.application.port.out.company.HomePageReader;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * Reads a company's home page with the safety of {@link GuardedGet} for the icon {@link HomePageIcons} finds in it.
 * Only the beginning of a large page is read: the {@code <head>} with its icons comes first.
 */
@Component
class HttpHomePageReader implements HomePageReader {

    /** Read of a page at most; the rest is left unread. */
    static final int MAX_BYTES = 1024 * 1024;

    private static final String ACCEPT = "text/html,application/xhtml+xml;q=0.9,*/*;q=0.8";

    private final GuardedGet get;

    HttpHomePageReader(RestClient.Builder builder) {
        this.get = new GuardedGet(builder);
    }

    @Override
    public HomePage read(String website) {
        GuardedGet.Fetched page = get.get(website, ACCEPT, MAX_BYTES);
        String address = page.address().toString();
        return new HomePage(
                address, HomePageIcons.declared(page.body(), address).orElse(null));
    }
}
