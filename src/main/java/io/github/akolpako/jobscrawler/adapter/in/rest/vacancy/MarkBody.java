package io.github.akolpako.jobscrawler.adapter.in.rest.vacancy;

import org.jspecify.annotations.Nullable;

/** @param text the agent's words; {@code null} unless the key is {@code other} */
record MarkBody(String key, @Nullable String text) {}
