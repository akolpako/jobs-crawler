package io.github.akolpako.jobscrawler.application.port.in.company;

import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

/**
 * The name a vacancy or an application shows for its employer: the stored company's name when it is linked to one,
 * so that a rename reaches every list and card; the name the site gave otherwise. The site's name stays in the
 * stored vacancy.
 *
 * @param names the names of stored companies by id
 */
public record ShownCompanies(Map<String, String> names) {

    public ShownCompanies {
        names = Map.copyOf(names);
    }

    /** The names of the companies of {@code companyIds}; {@code null} ids are skipped. */
    public static ShownCompanies of(QueryCompaniesUseCase companies, Stream<@Nullable String> companyIds) {
        return new ShownCompanies(
                companies.namesOf(companyIds.filter(Objects::nonNull).collect(Collectors.toSet())));
    }

    /**
     * @param posted the name the site gave; {@code null} when the posting hides the employer
     * @return {@code null} when the vacancy has neither a stored company nor a name from the site
     */
    public @Nullable String nameOf(@Nullable String companyId, @Nullable String posted) {
        String stored = companyId == null ? null : names.get(companyId);
        return stored == null ? posted : stored;
    }

    /**
     * @return the name the site gave when it differs from the {@linkplain #nameOf shown} one, case ignored;
     *     {@code null} otherwise
     */
    public @Nullable String postedOf(@Nullable String companyId, @Nullable String posted) {
        String shown = nameOf(companyId, posted);
        if (posted == null || shown == null || posted.equalsIgnoreCase(shown)) {
            return null;
        }
        return posted;
    }
}
