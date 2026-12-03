package io.github.akolpako.jobscrawler.application.port.in.tracker;

import io.github.akolpako.jobscrawler.application.port.out.shared.Paging;
import io.github.akolpako.jobscrawler.domain.tracker.Application;
import io.github.akolpako.jobscrawler.domain.tracker.ApplicationSegment;
import java.util.Locale;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * Which page of the applications to show.
 *
 * @param search part of the company or role, any case; {@code null} for no search, which a blank value means too
 * @param around the application whose page to show instead of {@code paging}'s; {@code null} for the page asked
 */
public record ApplicationQuery(
        ApplicationSegment segment,
        @Nullable String search,
        Paging paging,
        @Nullable ApplicationAnchor around) {

    public ApplicationQuery {
        Objects.requireNonNull(segment, "segment");
        Objects.requireNonNull(paging, "paging");
        search = search == null || search.isBlank() ? null : search.strip();
    }

    /** Whether the company or the role contains the search; every application does when there is none. */
    public static boolean finds(Application application, @Nullable String search) {
        if (search == null) {
            return true;
        }
        String wanted = search.toLowerCase(Locale.ROOT);
        return application.company().toLowerCase(Locale.ROOT).contains(wanted)
                || application.role().toLowerCase(Locale.ROOT).contains(wanted);
    }
}
