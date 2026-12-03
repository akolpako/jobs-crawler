package io.github.akolpako.jobscrawler.adapter.in.rest.review;

import org.jspecify.annotations.Nullable;

/**
 * A mark of the agent or a flag of the server.
 *
 * @param label  the hard rule's label, or the agent's words of an {@code other} mark
 * @param system  a flag of the server rather than a mark of the agent
 * @param unclear what the hard rule calls unclear; {@code null} for an {@code other} mark, a system flag and a rule
 *                the criteria no longer have
 */
record ReviewFlagBody(
        String key, String label, boolean system, @Nullable String unclear) {}
