package io.github.akolpako.jobscrawler.adapter.in.rest.duplicate;

import io.github.akolpako.jobscrawler.adapter.in.rest.vacancy.DuplicateLinkBody;
import org.jspecify.annotations.Nullable;

/**
 * A vacancy of a group of similar ones and its tie to the group.
 *
 * @param mergedInto  the primary it is merged into; {@code null} unless it is {@code merged}
 * @param duplicateOf the earlier vacancy it is linked to; {@code null} when it is not linked
 * @param decision    the latest entry of the journal on its tie; {@code null} when it has no tie, or the tie was
 *                    decided before the journal, then {@code duplicateOf.similarity} is all there is
 */
record RelatedBody(
        DuplicateVacancyBody vacancy,
        @Nullable String mergedInto,
        @Nullable DuplicateLinkBody duplicateOf,
        @Nullable DecisionBody decision) {}
