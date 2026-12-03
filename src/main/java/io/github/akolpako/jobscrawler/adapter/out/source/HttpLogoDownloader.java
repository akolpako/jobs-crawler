package io.github.akolpako.jobscrawler.adapter.out.source;

import io.github.akolpako.jobscrawler.application.port.out.company.LogoDownloader;
import io.github.akolpako.jobscrawler.application.port.out.company.LogoPng;
import io.github.akolpako.jobscrawler.application.port.out.company.LogoRefusedException;
import javax.imageio.ImageIO;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * Downloads a logo from a site's image store or a company's site with the safety of {@link GuardedGet}. Whatever
 * goes wrong is a {@link LogoRefusedException} with the reason: a logo is never worth an error of a collection or of
 * the agent's call.
 */
@Component
class HttpLogoDownloader implements LogoDownloader {

    private static final String ACCEPT = "image/png,image/jpeg,image/gif,image/webp,image/x-icon,image/*;q=0.8";

    private final GuardedGet get;

    HttpLogoDownloader(RestClient.Builder builder) {
        this.get = new GuardedGet(builder);
        // The readers of ICO and WebP are found through the class path of the application, not of the JDK.
        ImageIO.scanForPlugins();
    }

    /** One byte over the limit is read, enough to tell the file is too large. */
    @Override
    public LogoPng download(String link) {
        return LogoImages.toPng(get.get(link, ACCEPT, LogoImages.MAX_BYTES + 1).body());
    }
}
