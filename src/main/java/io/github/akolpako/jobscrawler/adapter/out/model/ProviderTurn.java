package io.github.akolpako.jobscrawler.adapter.out.model;

import java.util.Objects;

/** One message of the conversation, as plain text. */
public record ProviderTurn(Role role, String text) {

    public enum Role {
        USER,
        ASSISTANT
    }

    public ProviderTurn {
        Objects.requireNonNull(role, "role");
        Objects.requireNonNull(text, "text");
    }
}
