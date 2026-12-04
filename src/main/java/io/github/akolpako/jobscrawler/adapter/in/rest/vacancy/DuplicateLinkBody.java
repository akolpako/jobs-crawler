package io.github.akolpako.jobscrawler.adapter.in.rest.vacancy;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ApiKeys;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.domain.vacancy.DuplicateLink;
import org.jspecify.annotations.Nullable;

/**
 * The vacancy this one may repeat.
 *
 * @param similarity of the two texts, from 0 to 1
 * @param kind       {@code doubtful} (another site, texts too different to merge), {@code parallel} (the same site
 *                   under another number, both listed) or {@code reposted} (the same site, the other one gone)
 */
public record DuplicateLinkBody(
        String vacancyId,
        double similarity,
        @KeysOf(DuplicateLink.Kind.class) String kind) {

    public static @Nullable DuplicateLinkBody from(@Nullable DuplicateLink link) {
        return link == null
                ? null
                : new DuplicateLinkBody(link.vacancyId(), link.similarity(), ApiKeys.of(link.kind()));
    }
}
