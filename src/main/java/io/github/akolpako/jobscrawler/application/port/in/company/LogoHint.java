package io.github.akolpako.jobscrawler.application.port.in.company;

import io.github.akolpako.jobscrawler.domain.company.CompanyRefusal;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import io.github.akolpako.jobscrawler.domain.shared.Texts;
import org.jspecify.annotations.Nullable;

/**
 * Where the agent found a logo of a company.
 *
 * @param logoUrl the direct address of a square picture of the company the agent saw in search results;
 *                {@code null} when it saw none
 * @param website the company's home page, which the server reads for the icon it declares when {@code logoUrl}
 *                gives no logo; {@code null} when the agent did not find it
 */
public record LogoHint(@Nullable String logoUrl, @Nullable String website) {

    public LogoHint {
        logoUrl = Texts.blankToNull(logoUrl);
        website = Texts.blankToNull(website);
        if (logoUrl == null && website == null) {
            throw new InvalidValueException(CompanyRefusal.LOGO_HINT.with());
        }
    }
}
