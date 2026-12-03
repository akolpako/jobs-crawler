package io.github.akolpako.jobscrawler.adapter.in.mcp.company;

import io.github.akolpako.jobscrawler.domain.company.Company;
import io.github.akolpako.jobscrawler.domain.company.CompanyLogo;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * A company whose logo the logo agent looks for.
 *
 * @param refused the last link, which failed for a while only; {@code null} when nothing was tried
 */
record LogoTaskView(
        String id,
        String name,
        List<String> aliases,
        @Nullable RefusedLinkView refused) {

    static LogoTaskView from(Company company) {
        RefusedLinkView refused = company.logo() instanceof CompanyLogo.Refused last
                ? new RefusedLinkView(last.link(), last.reason(), last.attempts())
                : null;
        return new LogoTaskView(
                Objects.requireNonNull(company.id(), "stored company has no id"),
                company.name(),
                company.aliases(),
                refused);
    }
}
