package io.github.akolpako.jobscrawler.application.fake;

import io.github.akolpako.jobscrawler.application.port.out.company.LogoDownloader;
import io.github.akolpako.jobscrawler.application.port.out.company.LogoPng;
import io.github.akolpako.jobscrawler.application.port.out.company.LogoRefusedException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Answers the links it was given a picture for, fails those given as failing for a while with "answered HTTP 503",
 * and refuses every other one with "answered HTTP 404", as an image store does for a file it does not have. Keeps the links it was asked, in order.
 */
public final class FakeLogoDownloader implements LogoDownloader {

    /** What a picture given without bytes of its own downloads as. */
    public static final LogoPng PICTURE = new LogoPng(new byte[] {(byte) 0x89, 'P', 'N', 'G'});

    private final Map<String, LogoPng> pictures = new HashMap<>();
    private final Map<String, String> refusals = new HashMap<>();
    private final List<String> asked = new ArrayList<>();
    private final Set<String> temporary = new HashSet<>();

    public FakeLogoDownloader withPicture(String link) {
        return withPicture(link, PICTURE);
    }

    public FakeLogoDownloader withPicture(String link, LogoPng picture) {
        pictures.put(link, picture);
        return this;
    }

    /** The link's server fails with 503 until a picture is given for it. */
    public FakeLogoDownloader withTemporaryFailure(String link) {
        temporary.add(link);
        return this;
    }

    public FakeLogoDownloader withRefusal(String link, String reason) {
        refusals.put(link, reason);
        return this;
    }

    @Override
    public LogoPng download(String link) {
        asked.add(link);
        LogoPng picture = pictures.get(link);
        if (picture != null) {
            return picture;
        }
        if (temporary.contains(link)) {
            throw new LogoRefusedException(link + " answered HTTP 503", true, null);
        }
        throw new LogoRefusedException(refusals.getOrDefault(link, link + " answered HTTP 404"));
    }

    /** The links asked so far, in order. */
    public List<String> asked() {
        return List.copyOf(asked);
    }
}
