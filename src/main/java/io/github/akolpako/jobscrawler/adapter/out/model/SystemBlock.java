package io.github.akolpako.jobscrawler.adapter.out.model;

import java.util.Objects;

/** A block of the system prompt; {@code cached} asks the provider to keep it between calls. */
public record SystemBlock(String text, boolean cached) {

    public SystemBlock {
        Objects.requireNonNull(text, "text");
    }
}
