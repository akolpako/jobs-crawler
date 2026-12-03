package io.github.akolpako.jobscrawler.application.port.out.company;

/**
 * Downloads an employer's logo with one request, following a few redirects, and turns it into a {@link LogoPng}.
 * PNG, JPEG, GIF, WebP and ICO are taken; SVG is not.
 */
public interface LogoDownloader {

    /**
     * @param link a web address of an image
     * @throws LogoRefusedException with the reason when the link gives no logo the server takes
     */
    LogoPng download(String link);
}
