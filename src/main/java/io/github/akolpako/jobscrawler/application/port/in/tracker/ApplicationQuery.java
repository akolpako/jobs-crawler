package io.github.akolpako.jobscrawler.application.port.in.tracker;

import io.github.akolpako.jobscrawler.application.port.out.shared.Paging;
import io.github.akolpako.jobscrawler.domain.company.Company;
import io.github.akolpako.jobscrawler.domain.tracker.Application;
import io.github.akolpako.jobscrawler.domain.tracker.ApplicationSegment;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

/**
 * Which page of the applications to show.
 *
 * @param search part of the company, its name or aliases in the database, or the role, any case; {@code null} for no search, which a blank value means too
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

    /**
     * Whether the company or the role contains the search, or the application belongs to one of {@code named}: the ids
     * of the companies whose name or an alias contains it. Every application matches when there is no search.
     */
    public static boolean finds(Application application, @Nullable String search, Set<String> named) {
        if (search == null) {
            return true;
        }
        String companyId = application.companyId();
        return contains(application.company(), search)
                || contains(application.role(), search)
                || companyId != null && named.contains(companyId);
    }

    /** The ids of the companies whose name or an alias contains the search; none when there is no search. */
    public static Set<String> companiesNamed(List<Company> companies, @Nullable String search) {
        if (search == null) {
            return Set.of();
        }
        return companies.stream()
                .filter(company -> Stream.concat(Stream.of(company.name()), company.aliases().stream())
                        .anyMatch(name -> contains(name, search)))
                .map(Company::id)
                .filter(Objects::nonNull)
                .collect(Collectors.toUnmodifiableSet());
    }

    private static boolean contains(String text, String search) {
        return text.toLowerCase(Locale.ROOT).contains(search.toLowerCase(Locale.ROOT));
    }
}
