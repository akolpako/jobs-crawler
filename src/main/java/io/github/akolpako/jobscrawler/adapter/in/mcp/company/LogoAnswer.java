package io.github.akolpako.jobscrawler.adapter.in.mcp.company;

import io.github.akolpako.jobscrawler.application.port.in.company.LogoOutcome;
import org.jspecify.annotations.Nullable;

/**
 * What {@code company_save_logo} adds to the company about the logo given.
 *
 * @param refused why no link gave a picture; {@code null} when one did or none was tried
 * @param note    that a logo stored before stays, and why; {@code null} when the company had none or it was replaced
 */
record LogoAnswer(@Nullable String refused, @Nullable String note) {

    static final LogoAnswer NONE = new LogoAnswer(null, null);

    static LogoAnswer of(LogoOutcome outcome) {
        return switch (outcome) {
            case LogoOutcome.Stored stored -> NONE;
            case LogoOutcome.Refused(String reason) -> new LogoAnswer(reason, null);
            case LogoOutcome.AlreadyFrom(String from) ->
                new LogoAnswer(null, "already stored from " + from + "; nothing was downloaded");
            case LogoOutcome.NotReplaced(String reason) ->
                new LogoAnswer(reason, "not replaced: no link gave a picture, the stored logo stays");
        };
    }
}
