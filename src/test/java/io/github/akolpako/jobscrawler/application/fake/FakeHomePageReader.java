package io.github.akolpako.jobscrawler.application.fake;

import io.github.akolpako.jobscrawler.application.port.out.company.HomePage;
import io.github.akolpako.jobscrawler.application.port.out.company.HomePageReader;
import io.github.akolpako.jobscrawler.application.port.out.company.LogoRefusedException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Answers the pages it was given, fails those given as failing for a while with "answered HTTP 503", and answers
 * every other address as a page that declares no icon, as most sites do. Keeps the addresses it was asked, in order.
 */
public final class FakeHomePageReader implements HomePageReader {

    private final Map<String, HomePage> pages = new HashMap<>();
    private final Set<String> temporary = new HashSet<>();
    private final List<String> asked = new ArrayList<>();

    /** The page at {@code website} declares {@code icon}. */
    public FakeHomePageReader withIcon(String website, String icon) {
        pages.put(website, new HomePage(website, icon));
        return this;
    }

    /** The page at {@code website} redirects to {@code address}, which declares no icon. */
    public FakeHomePageReader withRedirect(String website, String address) {
        pages.put(website, new HomePage(address, null));
        return this;
    }

    public FakeHomePageReader withTemporaryFailure(String website) {
        temporary.add(website);
        return this;
    }

    @Override
    public HomePage read(String website) {
        asked.add(website);
        if (temporary.contains(website)) {
            throw new LogoRefusedException(website + " answered HTTP 503", true, null);
        }
        return pages.getOrDefault(website, new HomePage(website, null));
    }

    /** The addresses asked so far, in order. */
    public List<String> asked() {
        return List.copyOf(asked);
    }
}
