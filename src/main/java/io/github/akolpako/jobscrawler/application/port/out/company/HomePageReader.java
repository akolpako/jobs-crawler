package io.github.akolpako.jobscrawler.application.port.out.company;

/**
 * Reads a company's home page for the icon it declares, with one request following a few redirects and the same
 * limits as {@link LogoDownloader}.
 */
public interface HomePageReader {

    /**
     * @param website the address of the home page
     * @throws LogoRefusedException with the reason when the page cannot be read
     */
    HomePage read(String website);
}
