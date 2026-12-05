package io.github.akolpako.jobscrawler.application.port.in.company;

import io.github.akolpako.jobscrawler.domain.company.Company;
import java.util.List;
import java.util.Optional;

/** The logos of companies: what the UI shows instead of the letters of the name, and what the agent finds. */
public interface CompanyLogoUseCase {

    /**
     * The stored logo, a PNG of 128 by 128 pixels.
     *
     * @return empty when the company has no logo
     * @throws UnknownCompanyException when no company has the id
     */
    Optional<byte[]> logo(String companyId);

    /** The ids of the companies with a logo, for the UI to know which logos to ask for. */
    List<String> companiesWithLogo();

    /**
     * Downloads the logo the agent found, unless the company has one: {@code logoUrl} first, then the icon the home
     * page {@code website} declares, then the {@code apple-touch-icon.png} and the {@code favicon.ico} at the root of
     * the site; four requests at most. The refusal is kept with the company under {@code logoUrl}, or {@code website}
     * without one: a hint led by that link
     * again is refused without a request, unless it failed for a while only and has attempts left. The company stays
     * missing its logo, so the agent may bring another link.
     *
     * @throws UnknownCompanyException when no company has the id
     */
    LogoOutcome fromAgent(String companyId, LogoHint hint);

    /**
     * Keeps that the logo agent found neither the company's site nor a logo of it, so it is not listed again; a
     * company with a logo keeps it.
     *
     * @throws UnknownCompanyException when no company has the id
     */
    void notFound(String companyId);

    /**
     * The companies whose logo the logo agent should look for, by name, at most {@code limit}: without a logo, without
     * a link refused for good (a link that failed for a while only and has attempts left counts as not refused), and
     * without a posting's link the server will try itself.
     */
    List<Company> logosToFind(int limit);

    /**
     * Lists again for the logo agent the companies whose hint gave a site alone and whose site had no
     * {@code apple-touch-icon.png} at its root, refused before the server read home pages, and those whose site
     * answered 400, 401 or 403 to its home page or root icon, and those whose home page declared no icon the server
     * took before it tried the {@code favicon.ico}: their refusal is forgotten. A refusal of a picture
     * itself or of a link on another service stays. Sends no request.
     *
     * @return the names of those companies; empty on a second call
     */
    List<String> recheckSiteRefusals();
}
